#!/usr/bin/env bash
# =============================================================================
# create-github-release.sh — HLMV Android için sıfırdan taze GitHub Release
# =============================================================================
# Bu script GitHub Actions (release.yml) içinden çalıştırılmak üzere yazıldı.
# Amacı: derlenmiş ve imzalanmış APK'yı artifact olarak yüklemek yerine,
# doğrudan bir GitHub Release oluşturup APK'yı (ve checksum dosyasını)
# release'in kendisine eklemek; release notlarını da sürüm bilgisi,
# commit geçmişi, checksum ve imzalama detaylarıyla otomatik üretmek.
#
# Gereksinimler:
#   - gh (GitHub CLI, runner'larda hazır gelir)
#   - git (changelog üretimi için tam checkout gerekir: fetch-depth: 0)
#   - GH_TOKEN ortam değişkeni (workflow'da secrets.GITHUB_TOKEN verilir,
#     permissions.contents: write kapsamı yeterlidir)
#
# Ortam değişkenleri (hepsi opsiyonel, workflow uygunlarını set eder):
#   RELEASE_TAG         Oluşturulacak/ek tutturulacak tag. Boşsa otomatik:
#                       v<versionName>-b<run_number>
#   RELEASE_PRERELEASE  "true" ise release prerelease işaretlenir.
#   APK_PATH            APK yolu (varsayılan: dist/hlmv-release.apk)
#   SIGNING_MODE        "secret" (gerçek keystore) veya "fallback" (CI'ın
#                       ürettiği geçici anahtar) — notlara uyarı olarak yazılır.
#   SIGNER_SHA256       apksigner çıktısından workflow'un yakaladığı sertifika
#                       SHA-256 parmak izi (varsa notlara eklenir).
#   GITHUB_REPOSITORY   "owner/repo" (Actions otomatik set eder)
#   GITHUB_SHA          Derlenen commit (tag yoksa release bu commit'e bağlanır)
#   GITHUB_RUN_ID/NUMBER, GITHUB_ACTOR, GITHUB_REF_NAME — notlardaki build bilgisi
#
# Davranış:
#   1. app/build.gradle.kts içinden versionName/versionCode/minSdk/targetSdk/
#      compileSdk değerlerini okur.
#   2. APK için SHA-256 checksum dosyası üretir (APK'nın yanına yazar).
#   3. Bir önceki tag'den bu yana gelen commit'leri changelog olarak toplar.
#   4. Detaylı release notlarını (dist/release-notes.md) oluşturur.
#   5. Tag için release yoksa yenisini oluşturur; varsa APK + checksum +
#      notları --clobber ile günceller (idempotent: tekrar koşmak güvenlidir).
# =============================================================================

set -euo pipefail

# ---------------------------------------------------------------------------
# 0) Ayarlar ve yollar
# ---------------------------------------------------------------------------
APK_PATH="${APK_PATH:-dist/hlmv-release.apk}"
SIGNING_MODE="${SIGNING_MODE:-fallback}"
REPO="${RELEASE_REPO:-${GITHUB_REPOSITORY:-}}"
NOTES_PATH="dist/release-notes.md"
CHECKSUM_BASENAME="$(basename "$APK_PATH").sha256"
BUILD_GRADLE="app/build.gradle.kts"

if [ ! -f "$APK_PATH" ]; then
  echo "Error: APK not found: $APK_PATH" >&2
  exit 1
fi
mkdir -p "$(dirname "$NOTES_PATH")"

# ---------------------------------------------------------------------------
# 1) Sürüm bilgisini build.gradle.kts'ten oku
#    Küçük regex'lerle ilk eşleşme alınır; bulunamazsa "bilinmiyor" yazılır,
#    release yine de oluşturulur (script notlar yüzünden patlamamalı).
# ---------------------------------------------------------------------------
read_gradle_string() {
  local key="$1"
  grep -E "^[[:space:]]*${key}[[:space:]]*=" "$BUILD_GRADLE" 2>/dev/null \
    | head -n 1 | sed -E 's/.*\"([^\"]+)\".*/\1/' || true
}
read_gradle_int() {
  local key="$1"
  grep -E "^[[:space:]]*${key}[[:space:]]*=" "$BUILD_GRADLE" 2>/dev/null \
    | head -n 1 | grep -oE '[0-9]+' | head -n 1 || true
}

VERSION_NAME="$(read_gradle_string versionName)"
VERSION_CODE="$(read_gradle_int versionCode)"
MIN_SDK="$(read_gradle_int minSdk)"
TARGET_SDK="$(read_gradle_int targetSdk)"
COMPILE_SDK="$(read_gradle_int compileSdk)"
[ -n "$VERSION_NAME" ] || VERSION_NAME="unknown"
[ -n "$VERSION_CODE" ] || VERSION_CODE="unknown"
[ -n "$MIN_SDK" ] || MIN_SDK="unknown"
[ -n "$TARGET_SDK" ] || TARGET_SDK="unknown"
[ -n "$COMPILE_SDK" ] || COMPILE_SDK="unknown"

# ---------------------------------------------------------------------------
# 2) Release tag'ini belirle
#    Workflow tag'e push'landıysa o tag kullanılır; dispatch ile elle tag
#    verildiyse o; hiçbiri yoksa v<versionName>-b<run_number> üretilir.
#    Böylece her main push'u/experimental build taze bir release alır.
# ---------------------------------------------------------------------------
RELEASE_TAG="${RELEASE_TAG:-}"
RELEASE_PRERELEASE="${RELEASE_PRERELEASE:-false}"

if [ -z "$RELEASE_TAG" ]; then
  if [ "${GITHUB_REF_TYPE:-}" = "tag" ] && [ -n "${GITHUB_REF_NAME:-}" ]; then
    RELEASE_TAG="$GITHUB_REF_NAME"
  else
    RUN_NUMBER="${GITHUB_RUN_NUMBER:-1}"
    RELEASE_TAG="v${VERSION_NAME}-b${RUN_NUMBER}"
    # Otomatik üretilen (main/dispatch) build'ler test sürümü sayılır.
    RELEASE_PRERELEASE="true"
  fi
fi

# Tag adı -alpha/-beta/-rc içeriyorsa otomatik prerelease yap.
case "$RELEASE_TAG" in
  *"-alpha"*|*"-beta"*|*"-rc"*) RELEASE_PRERELEASE="true" ;;
esac

RELEASE_TITLE="HLMV Android ${VERSION_NAME} (${RELEASE_TAG})"

# ---------------------------------------------------------------------------
# 3) Checksum üret (APK'nın yanında <apk>.sha256 dosyası)
# ---------------------------------------------------------------------------
APK_SHA256="$(sha256sum "$APK_PATH" | awk '{print $1}')"
(
  cd "$(dirname "$APK_PATH")"
  sha256sum "$(basename "$APK_PATH")" > "$CHECKSUM_BASENAME"
)
APK_SIZE_BYTES="$(stat -c%s "$APK_PATH")"
APK_SIZE_HUMAN="$(numfmt --to=iec-i --suffix=B "$APK_SIZE_BYTES" 2>/dev/null || echo "${APK_SIZE_BYTES} bytes")"

# ---------------------------------------------------------------------------
# 4) Changelog: bir önceki tag -> HEAD aralığındaki commit'ler
#    Tag listesi version sırasına göre dizilir, güncel tag hariç tutulur.
#    Hiç tag yoksa tüm geçmiş HEAD'den geriye listelenir.
# ---------------------------------------------------------------------------
PREVIOUS_TAG="$(
  git tag --sort=-version:refname 2>/dev/null \
    | grep -vxF "$RELEASE_TAG" \
    | head -n 1 || true
)"

if [ -n "$PREVIOUS_TAG" ]; then
  CHANGELOG_RANGE="${PREVIOUS_TAG}..HEAD"
else
  CHANGELOG_RANGE="HEAD"
fi

CHANGELOG="$(
  git log --pretty=format:'- %s (%h)' --no-merges -n 100 "$CHANGELOG_RANGE" 2>/dev/null || true
)"
if [ -z "$CHANGELOG" ]; then
  CHANGELOG="- No commit changes recorded for this release."
fi

# ---------------------------------------------------------------------------
# 5) İmzalama açıklaması (SIGNING_MODE'a göre uyarı metni değişir)
# ---------------------------------------------------------------------------
if [ "$SIGNING_MODE" = "secret" ]; then
  SIGNING_DESCRIPTION="This APK was signed with the production keystore from GitHub Secrets (SIGNING_KEYSTORE_BASE64). Future releases signed with the same key can update over it without issues."
else
  SIGNING_DESCRIPTION="> **Warning:** This APK was signed with an **ephemeral CI key** generated during the GitHub Actions run. This key is not permanent; it cannot update builds signed with a different key (signature mismatch). For testing only; for permanent releases, add the production keystore to GitHub Secrets (SIGNING_*)."
fi

SIGNER_SHA256_LINE=""
if [ -n "${SIGNER_SHA256:-}" ]; then
  SIGNER_SHA256_LINE="- Signing certificate SHA-256: ${SIGNER_SHA256}"
fi

BUILD_DATE="$(date -u +"%Y-%m-%d %H:%M UTC")"
COMMIT_SHORT="$(git rev-parse --short HEAD 2>/dev/null || echo "unknown")"
COMMIT_FULL="$(git rev-parse HEAD 2>/dev/null || echo "unknown")"
RUN_LINE="local run"
if [ -n "${GITHUB_RUN_ID:-}" ] && [ -n "$REPO" ]; then
  RUN_LINE="https://github.com/${REPO}/actions/runs/${GITHUB_RUN_ID}"
fi

# ---------------------------------------------------------------------------
# 6) Release notlarını üret (dist/release-notes.md)
#    Kod bloklarında ~~~ kullanılıyor ki backtick kaçışlarına gerek kalmasın.
# ---------------------------------------------------------------------------
cat > "$NOTES_PATH" <<EOF
# HLMV Android — ${VERSION_NAME} (${RELEASE_TAG})

Android edition of the GoldSrc (.mdl / T.mdl) model viewer/studio. This release
was built and signed from scratch on GitHub Actions; the APK is attached
directly to the release (no artifact upload is used).

## Version Information

| Field | Value |
| --- | --- |
| Version name | ${VERSION_NAME} |
| Version code | ${VERSION_CODE} |
| Tag | ${RELEASE_TAG} |
| Type | $([ "$RELEASE_PRERELEASE" = "true" ] && echo "Prerelease" || echo "Stable release") |
| Commit | ${COMMIT_SHORT} (\`${COMMIT_FULL}\`) |
| Previous tag | ${PREVIOUS_TAG:-none (initial release)} |
| Build date (UTC) | ${BUILD_DATE} |
| Built by | ${GITHUB_ACTOR:-unknown} |
| Workflow run | ${RUN_LINE} |

## Files

| File | Size | SHA-256 |
| --- | --- | --- |
| hlmv-release.apk | ${APK_SIZE_HUMAN} (${APK_SIZE_BYTES} bytes) | \`${APK_SHA256}\` |
| hlmv-release.apk.sha256 | — | Checksum file for the APK |

## Changes in This Release

${CHANGELOG}

## Highlights

- GoldSrc v10 (.mdl / T.mdl) viewing: models, skeleton, hitboxes, attachments and animated 3D preview.
- Animation tab: sequence selection, autoplay, loop, speed and frame scrubbing controls.
- Right-side docked Inspector panel (Anim / Body / Textures / Rig / Info tabs) and a pill-shaped quick action bar at the bottom: Open, Decompile, Compile, Reset View.
- Crowbar-layout decompile: .qc, reference/root .smd, <model>_anims/*.smd and indexed .bmp textures.
- One-step compile: pick a QC (.qc) folder and output is written automatically under /storage/emulated/0/hlmv/models/ as <file_name>.mdl; progress and logs are shown in a 60% black scrim popup.
- Storage permission flow (all-files access / legacy write permission) and crash reporter.

## Installation

~~~bash
adb install -r hlmv-release.apk
~~~

Without a computer, download the APK and open it in a file manager, then allow
installs from unknown sources when prompted.

## System Requirements

- Android ${MIN_SDK} (API ${MIN_SDK}) or later (target API ${TARGET_SDK}, compile API ${COMPILE_SDK}).
- Works with GoldSrc .mdl files; .glb/glTF is not supported.

## Signing

${SIGNING_DESCRIPTION}
${SIGNER_SHA256_LINE}

## Verification

To verify the integrity of the APK:

~~~bash
sha256sum -c hlmv-release.apk.sha256
~~~

CI automatically verifies the signature with apksigner verify after the build.

## Notes

- The output folder (models) is created automatically on first compile; the app needs storage permission.
- Logs in the decompile/compile screens are kept for debugging.

---
*These release notes were generated automatically by scripts/create-github-release.sh.*
EOF

echo "Release notes written: $NOTES_PATH"
echo "Tag: $RELEASE_TAG (prerelease=$RELEASE_PRERELEASE)"
echo "APK SHA-256: $APK_SHA256"

# ---------------------------------------------------------------------------
# 7) Release'i oluştur veya güncelle
#    gh release view ile önceden var mı kontrol edilir:
#    - Yoksa: gh release create (tag yoksa belirtilen commit'e tag atar).
#    - Varsa: aynı başlık/notlarla edit + dosyaları --clobber ile güncelle.
#    Böylece aynı tag ile workflow tekrar koşulursa hata vermez.
# ---------------------------------------------------------------------------
GH_REPO_ARGS=()
if [ -n "$REPO" ]; then
  GH_REPO_ARGS+=(--repo "$REPO")
fi

RELEASE_EXISTS=false
if gh release view "$RELEASE_TAG" "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" >/dev/null 2>&1; then
  RELEASE_EXISTS=true
fi

# gh release create'a verilecek isteğe bağlı bayraklar dizisi
CREATE_EXTRA_ARGS=()
if [ "$RELEASE_PRERELEASE" = "true" ]; then
  CREATE_EXTRA_ARGS+=(--prerelease)
fi
# Tag yerelde yoksa release'i GITHUB_SHA'ya (veya HEAD'e) bağla.
if ! git rev-parse -q --verify "refs/tags/${RELEASE_TAG}" >/dev/null 2>&1; then
  CREATE_EXTRA_ARGS+=(--target "${GITHUB_SHA:-HEAD}")
fi

ASSET_FILES=("$APK_PATH" "$(dirname "$APK_PATH")/${CHECKSUM_BASENAME}" "$NOTES_PATH")

if [ "$RELEASE_EXISTS" = "true" ]; then
  echo "Release already exists ($RELEASE_TAG), updating notes and files..."
  gh release edit "$RELEASE_TAG" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" \
    --title "$RELEASE_TITLE" \
    --notes-file "$NOTES_PATH"
  gh release upload "$RELEASE_TAG" "${ASSET_FILES[@]}" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" --clobber
else
  echo "Creating new release: $RELEASE_TAG"
  gh release create "$RELEASE_TAG" "${ASSET_FILES[@]}" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" \
    ${CREATE_EXTRA_ARGS[@]+"${CREATE_EXTRA_ARGS[@]}"} \
    --title "$RELEASE_TITLE" \
    --notes-file "$NOTES_PATH"
fi

# Sonuç URL'sini yazdır (workflow logunda görünür).
gh release view "$RELEASE_TAG" "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" --json url --jq .url 2>/dev/null || true
echo "Release complete: ${RELEASE_TAG}"
