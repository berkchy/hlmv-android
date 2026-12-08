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
  echo "HATA: APK bulunamadı: $APK_PATH" >&2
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
[ -n "$VERSION_NAME" ] || VERSION_NAME="bilinmiyor"
[ -n "$VERSION_CODE" ] || VERSION_CODE="bilinmiyor"
[ -n "$MIN_SDK" ] || MIN_SDK="bilinmiyor"
[ -n "$TARGET_SDK" ] || TARGET_SDK="bilinmiyor"
[ -n "$COMPILE_SDK" ] || COMPILE_SDK="bilinmiyor"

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
APK_SIZE_HUMAN="$(numfmt --to=iec-i --suffix=B "$APK_SIZE_BYTES" 2>/dev/null || echo "${APK_SIZE_BYTES} bayt")"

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
  CHANGELOG="- Bu sürüm için kayıtlı commit değişikliği bulunamadı."
fi

# ---------------------------------------------------------------------------
# 5) İmzalama açıklaması (SIGNING_MODE'a göre uyarı metni değişir)
# ---------------------------------------------------------------------------
if [ "$SIGNING_MODE" = "secret" ]; then
  SIGNING_DESCRIPTION="Bu APK, GitHub Secrets içindeki üretim keystore'u ile imzalandı (SIGNING_KEYSTORE_BASE64). Aynı anahtarla imzalanan sonraki sürümler üzerine sorunsuz güncellenebilir."
else
  SIGNING_DESCRIPTION="> **Uyarı:** Bu APK, GitHub Actions'ın koşu sırasında ürettiği **geçici (ephemeral) CI anahtarıyla** imzalandı. Bu anahtar kalıcı değildir; farklı bir anahtarla imzalanmış sürümlerin üzerine güncelleme kurulamaz (imza uyuşmazlığı). Test amaçlıdır; kalıcı sürümler için üretim keystore'unu GitHub Secrets'a (SIGNING_*) tanımlar."
fi

SIGNER_SHA256_LINE=""
if [ -n "${SIGNER_SHA256:-}" ]; then
  SIGNER_SHA256_LINE="- İmzalayan sertifika SHA-256: ${SIGNER_SHA256}"
fi

BUILD_DATE="$(date -u +"%Y-%m-%d %H:%M UTC")"
COMMIT_SHORT="$(git rev-parse --short HEAD 2>/dev/null || echo "bilinmiyor")"
COMMIT_FULL="$(git rev-parse HEAD 2>/dev/null || echo "bilinmiyor")"
RUN_LINE="yerel çalıştırma"
if [ -n "${GITHUB_RUN_ID:-}" ] && [ -n "$REPO" ]; then
  RUN_LINE="https://github.com/${REPO}/actions/runs/${GITHUB_RUN_ID}"
fi

# ---------------------------------------------------------------------------
# 6) Release notlarını üret (dist/release-notes.md)
#    Kod bloklarında ~~~ kullanılıyor ki backtick kaçışlarına gerek kalmasın.
# ---------------------------------------------------------------------------
cat > "$NOTES_PATH" <<EOF
# HLMV Android — ${VERSION_NAME} (${RELEASE_TAG})

GoldSrc (.mdl / T.mdl) model görüntüleyici/stüdyonun Android sürümü. Bu release,
GitHub Actions üzerinde sıfırdan derlenip imzalandı; APK, release'in kendisine
ek olarak iliştirilmiştir (artifact yüklemesi kullanılmaz).

## Sürüm Bilgisi

| Alan | Değer |
| --- | --- |
| Sürüm (versionName) | ${VERSION_NAME} |
| Sürüm kodu (versionCode) | ${VERSION_CODE} |
| Tag | ${RELEASE_TAG} |
| Tür | $([ "$RELEASE_PRERELEASE" = "true" ] && echo "Prerelease" || echo "Stable release") |
| Commit | ${COMMIT_SHORT} (\`${COMMIT_FULL}\`) |
| Önceki tag | ${PREVIOUS_TAG:-yok (ilk sürüm)} |
| Derleme tarihi (UTC) | ${BUILD_DATE} |
| Derleyen | ${GITHUB_ACTOR:-bilinmiyor} |
| Workflow koşusu | ${RUN_LINE} |

## İndirilecek Dosyalar

| Dosya | Boyut | SHA-256 |
| --- | --- | --- |
| hlmv-release.apk | ${APK_SIZE_HUMAN} (${APK_SIZE_BYTES} bayt) | \`${APK_SHA256}\` |
| hlmv-release.apk.sha256 | — | APK'nın checksum dosyası |

## Bu Sürümdeki Değişiklikler

${CHANGELOG}

## Öne Çıkan Özellikler

- GoldSrc v10 (.mdl / T.mdl) görüntüleme: modeller, iskelet, hitbox, attachment ve animasyon renkleriyle 3D önizleme.
- Animasyon sekmesi: sekans seçimi, otomatik oynatma, döngü, hız ve kare kaydırma kontrolleri.
- Sağ kenara sabitlenmiş Inspector paneli (Anim / Body / Textures / Rig / Info sekmeleri) ve altta hap (pill) şeklinde hızlı eylem çubuğu: Aç, Ayrıştır, Derle, Görünümü Sıfırla.
- Crowbar düzeninde ayrıştırma: .qc, referans/root .smd, <model>_anims/*.smd ve indeksli .bmp dokular.
- Tek adımlı derleme: QC (.qc) klasörü seçilir, çıktı otomatik olarak cihazda /storage/emulated/0/hlmv/models/ altına <dosya_adi>.mdl olarak yazılır; ilerleme ve günlükler %60 karartmalı açılır pencerede gösterilir.
- Depolama izinleri akışı (tüm dosya erişimi / legacy yazma izni) ve uygulama çökme raporlayıcı.

## Kurulum

~~~bash
adb install -r hlmv-release.apk
~~~

Bilgisayar kullanmadan kurmak için APK'yı indirdikten sonra dosya yöneticisinden
açıp "bilinmeyen kaynaklara izin ver" uyarısını onaylamanız gerekir.

## Sistem Gereksinimleri

- Android ${MIN_SDK} (API ${MIN_SDK}) ve üzeri (hedef API ${TARGET_SDK}, derleme API ${COMPILE_SDK}).
- GoldSrc .mdl dosyaları ile çalışır; .glb/glTF desteklenmez.

## İmzalama

${SIGNING_DESCRIPTION}
${SIGNER_SHA256_LINE}

## Doğrulama

APK'nın bütünlüğünü doğrulamak için:

~~~bash
sha256sum -c hlmv-release.apk.sha256
~~~

CI, derleme sonrasında apksigner verify ile imza doğrulamasını otomatik yapar.

## Notlar

- Çıktı klasörü (models) ilk derlemede otomatik oluşturulur; uygulamanın depolama izni vermesi gerekir.
- Ayrıştırma/derleme ekranındaki günlükler hata ayıklama için saklanır.

---
*Bu release notu, scripts/create-github-release.sh tarafından otomatik üretilmiştir.*
EOF

echo "Release notları oluşturuldu: $NOTES_PATH"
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
  echo "Release zaten var ($RELEASE_TAG), notlar ve dosyalar güncelleniyor..."
  gh release edit "$RELEASE_TAG" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" \
    --title "$RELEASE_TITLE" \
    --notes-file "$NOTES_PATH"
  gh release upload "$RELEASE_TAG" "${ASSET_FILES[@]}" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" --clobber
else
  echo "Yeni release oluşturuluyor: $RELEASE_TAG"
  gh release create "$RELEASE_TAG" "${ASSET_FILES[@]}" \
    "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" \
    ${CREATE_EXTRA_ARGS[@]+"${CREATE_EXTRA_ARGS[@]}"} \
    --title "$RELEASE_TITLE" \
    --notes-file "$NOTES_PATH"
fi

# Sonuç URL'sini yazdır (workflow logunda görünür).
gh release view "$RELEASE_TAG" "${GH_REPO_ARGS[@]+"${GH_REPO_ARGS[@]}"}" --json url --jq .url 2>/dev/null || true
echo "Release tamamlandı: ${RELEASE_TAG}"
