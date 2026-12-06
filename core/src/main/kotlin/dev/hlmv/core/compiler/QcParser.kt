package dev.hlmv.core.compiler

data class Qc(
    var modelname: String = "model.mdl",
    var cd: String = ".",
    var cdtexture: String = ".",
    var scale: Float = 1f,
    var eyeposition: FloatArray = floatArrayOf(0f, 0f, 0f),
    var origin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val bodies: MutableList<QcBody> = ArrayList(),
    val bodygroups: MutableList<QcBodyGroup> = ArrayList(),
    val sequences: MutableList<QcSequence> = ArrayList(),
    val texRenderModes: MutableList<QcTexRenderMode> = ArrayList(),
    val texturegroups: MutableList<QcTextureGroup> = ArrayList(),
    val hitboxes: MutableList<QcHitbox> = ArrayList(),
    val attachments: MutableList<QcAttachment> = ArrayList(),
    val controllers: MutableList<QcController> = ArrayList()
)

data class QcBody(val name: String, val file: String, val blank: Boolean = false)

data class QcBodyGroup(val name: String, val models: List<QcBody>)

data class QcSequence(
    val name: String,
    val animationPaths: List<String>,
    var fps: Float = 30f,
    var numFrames: Int? = null,
    var loop: Boolean = false,
    var snap: Boolean = false,
    var delta: Boolean = false,
    var autoplay: Boolean = false,
    var activity: Int = 0,
    var activityName: String = "ACT_RESET",
    var actWeight: Int = 1,
    var motionType: Int = 0,
    var motionBone: Int = 0,
    var linearMovement: FloatArray = floatArrayOf(0f, 0f, 0f),
    val events: MutableList<QcEvent> = ArrayList()
)

data class QcEvent(val event: Int, val frame: Int, val type: Int = 0, val options: String = "")

data class QcTexRenderMode(val texture: String, val mode: String)

data class QcTextureGroup(val name: String, val families: List<List<String>>)

data class QcHitbox(val group: Int, val bone: String, val bbMin: FloatArray, val bbMax: FloatArray)

data class QcAttachment(val index: Int, val bone: String, val org: FloatArray, val type: Int = 0)

data class QcController(val index: Int, val bone: String, val type: Int, val start: Float, val end: Float, val rest: Int, val rloop: Boolean)

object QcParser {
    fun parse(text: String): Qc {
        val tokens = tokenize(text)
        var p = 0
        val qc = Qc()
        fun peek(offset: Int = 0): String? = tokens.getOrNull(p + offset)
        fun pop(): String = tokens.getOrNull(p++) ?: throw IllegalArgumentException("Unexpected end of QC")
        fun readFloat(default: Float = 0f): Float = pop().replace(",", ".").toFloatOrNull() ?: default
        fun readInt(default: Int = 0): Int = pop().toIntOrNull() ?: default
        fun readVec(): FloatArray = floatArrayOf(readFloat(), readFloat(), readFloat())
        fun expect(expected: String) {
            val token = pop()
            require(token == expected) { "Expected '$expected' but got '$token'" }
        }

        while (p < tokens.size) {
            val directive = pop()
            if (!directive.startsWith("$")) continue
            when (directive.lowercase()) {
                "\$modelname" -> qc.modelname = pop()
                "\$cd" -> qc.cd = pop()
                "\$cdtexture" -> qc.cdtexture = pop()
                "\$scale" -> qc.scale = readFloat(1f)
                "\$eyeposition" -> qc.eyeposition = readVec()
                "\$origin" -> qc.origin = readVec()
                "\$body" -> {
                    val name = pop()
                    if (name == "blank") {
                        qc.bodies.add(QcBody("blank", "", true))
                    } else {
                        val file = pop()
                        qc.bodies.add(QcBody(name, file))
                    }
                }
                "\$bodygroup" -> {
                    val name = pop()
                    val models = ArrayList<QcBody>()
                    expect("{")
                    while (peek() != null && peek() != "}") {
                        val token = pop()
                        if (token == "blank") {
                            models.add(QcBody("blank", "", true))
                        } else if (token == "studio") {
                            val modelName = if (peek() != null && peek() != "}") pop() else name
                            val file = if (peek() != null && peek() != "}" && peek() != "studio" && peek() != "blank") pop() else ""
                            models.add(QcBody(modelName, file))
                        } else {
                            models.add(QcBody(token, token))
                        }
                    }
                    expect("}")
                    qc.bodygroups.add(QcBodyGroup(name, models))
                }
                "\$texrendermode" -> qc.texRenderModes.add(QcTexRenderMode(pop(), pop().lowercase()))
                "\$texturegroup" -> {
                    val name = pop()
                    val families = ArrayList<List<String>>()
                    expect("{")
                    while (peek() != null && peek() != "}") {
                        if (peek() == "{") {
                            pop()
                            val family = ArrayList<String>()
                            while (peek() != null && peek() != "}") family.add(pop())
                            expect("}")
                            families.add(family)
                        } else {
                            pop()
                        }
                    }
                    expect("}")
                    qc.texturegroups.add(QcTextureGroup(name, families))
                }
                "\$hbox" -> qc.hitboxes.add(QcHitbox(readInt(), pop(), readVec(), readVec()))
                "\$attachment" -> {
                    val indexToken = pop()
                    val index = indexToken.toIntOrNull() ?: if (indexToken.equals("Mouth", true)) 4 else 0
                    qc.attachments.add(QcAttachment(index, pop(), readVec()))
                }
                "\$controller" -> {
                    val indexToken = pop()
                    val index = indexToken.toIntOrNull() ?: if (indexToken.equals("Mouth", true)) 4 else 0
                    val bone = pop()
                    val type = controllerType(pop())
                    val start = readFloat()
                    val end = readFloat()
                    val rest = readInt()
                    var rloop = false
                    if (peek()?.lowercase() == "rloop") { pop(); rloop = true }
                    qc.controllers.add(QcController(index, bone, type, start, end, rest, rloop))
                }
                "\$sequence" -> qc.sequences.add(parseSequence(qc, { peek(it) }, { pop() }, { expect(it) }))
            }
        }
        return qc
    }

    private fun parseSequence(qc: Qc, peek: (Int) -> String?, pop: () -> String, expect: (String) -> Unit): QcSequence {
        val name = pop()
        val animations = ArrayList<String>()
        var fps = 30f
        var numFrames: Int? = null
        var loop = false
        var snap = false
        var delta = false
        var autoplay = false
        var activity = 0
        var activityName = "ACT_RESET"
        var actWeight = 1
        var motionType = 0
        var motionBone = 0
        var linearMovement = floatArrayOf(0f, 0f, 0f)
        val events = ArrayList<QcEvent>()

        fun popToken(): String = pop()
        fun readFloat(): Float = popToken().replace(",", ".").toFloatOrNull() ?: 0f
        fun readInt(): Int = popToken().toIntOrNull() ?: 0

        fun applyMotion(token: String) {
            when (token.lowercase()) {
                "x", "motionx" -> motionType = motionType or 0x0001
                "y", "motiony" -> motionType = motionType or 0x0002
                "z", "motionz" -> motionType = motionType or 0x0004
                "xr", "ax", "motionxr" -> motionType = motionType or 0x0008
                "yr", "ay", "motionyr" -> motionType = motionType or 0x0010
                "zr", "az", "motionzr" -> motionType = motionType or 0x0020
                "lx", "motionlx" -> motionType = motionType or 0x0040
                "ly", "motionly" -> motionType = motionType or 0x0080
                "lz", "motionlz" -> motionType = motionType or 0x0100
                "lxr", "motionlxr" -> motionType = motionType or 0x0200
                "lyr", "motionlyr" -> motionType = motionType or 0x0400
                "lzr", "motionlzr" -> motionType = motionType or 0x0800
                "lm", "linear", "av" -> motionType = motionType or 0x1000
                "lq", "quadratic", "ah" -> motionType = motionType or 0x2000
                "reserved", "am" -> motionType = motionType or 0x4000
                "motionx" -> motionType = motionType or 0x0001
            }
        }

        var block = false
        if (peek(0) == "{") {
            popToken(); block = true
        } else if (peek(0) != null && !peek(0)!!.startsWith("$") && peek(0) != "fps" && peek(0) != "loop" && peek(0) != "numframes" && peek(0) != "numframes") {
            animations.add(popToken())
        }

        while (peek(0) != null) {
            val token = peek(0)!!
            if (block && token == "}") { popToken(); break }
            if (!block && token.startsWith("$")) break
            when (token.lowercase()) {
                "fps" -> { popToken(); fps = readFloat() }
                "numframes", "numframes" -> { popToken(); numFrames = readInt() }
                "loop" -> { popToken(); loop = true }
                "snap" -> { popToken(); snap = true }
                "delta" -> { popToken(); delta = true }
                "autoplay" -> { popToken(); autoplay = true }
                "act_reset", "act_idle", "act_guard", "act_walk", "act_run", "act_fly", "act_swim", "act_hop", "act_leap", "act_fall", "act_land", "act_strafe_left", "act_strafe_right", "act_roll_left", "act_roll_right", "act_turn_left", "act_turn_right", "act_crouch", "act_crouchidle", "act_stand", "act_use", "act_signal1", "act_signal2", "act_signal3", "act_twitch", "act_cower", "act_small_flinch", "act_big_flinch", "act_range_attack1", "act_range_attack2", "act_melee_attack1", "act_melee_attack2", "act_reload", "act_arm", "act_disarm", "act_eat", "act_diesimple", "act_diebackward", "act_dieforward", "act_dieviolent", "act_barnacle_hit", "act_barnacle_pull", "act_barnacle_chomp", "act_barnacle_chew", "act_sleep", "act_inspect_floor", "act_inspect_wall", "act_idle_angry", "act_walk_hurt", "act_run_hurt", "act_hover", "act_glide", "act_fly_left", "act_fly_right", "act_detect_scent", "act_sniff", "act_bite", "act_threat_display", "act_fear_display", "act_excited", "act_special_attack1", "act_special_attack2", "act_combat_idle", "act_walk_scared", "act_run_scared", "act_victory_dance", "act_die_headshot", "act_die_chestshot", "act_die_gutshot", "act_die_backshot", "act_flinch_head", "act_flinch_chest", "act_flinch_stomach", "act_flinch_leftarm", "act_flinch_rightarm", "act_flinch_leftleg", "act_flinch_rightleg" -> {
                    popToken()
                    activityName = token.uppercase()
                    activity = activityValue(activityName)
                    if (peek(0)?.toIntOrNull() != null) actWeight = readInt()
                }
                "motionbone" -> { popToken(); motionBone = readInt() }
                "motionx", "x" -> { popToken(); applyMotion(token) }
                "motiony", "y" -> { popToken(); applyMotion(token) }
                "motionz", "z" -> { popToken(); applyMotion(token) }
                "motionxr", "xr" -> { popToken(); applyMotion(token) }
                "motionyr", "yr" -> { popToken(); applyMotion(token) }
                "motionzr", "zr" -> { popToken(); applyMotion(token) }
                "lx", "ly", "lz", "motionlx", "motionly", "motionlz" -> { popToken(); applyMotion(token) }
                "lxr", "lyr", "lzr", "motionlxr", "motionlyr", "motionlzr" -> { popToken(); applyMotion(token) }
                "ax", "ay", "az" -> { popToken(); applyMotion(token) }
                "lm", "linear", "av" -> { popToken(); applyMotion(token) }
                "lq", "quadratic", "ah" -> { popToken(); applyMotion(token) }
                "reserved", "am" -> { popToken(); applyMotion(token) }
                "linearmovement" -> { popToken(); linearMovement = floatArrayOf(readFloat(), readFloat(), readFloat()) }
                "event" -> {
                    popToken()
                    val event = readInt()
                    val frame = readInt()
                    var type = 0
                    var options = ""
                    val next = peek(0)
                    if (next == "{") { popToken(); options = parseEventOptions(pop = { popToken() }, peek = { peek(0) }); expect("}") }
                    else if (next != null && next.toIntOrNull() != null) {
                        type = readInt()
                        if (peek(0) != null && peek(0) != "}" && peek(0) != "event" && !peek(0)!!.startsWith("$")) options = popToken()
                    } else if (next != null && next != "}" && !next.startsWith("$")) options = popToken()
                    events.add(QcEvent(event, frame, type, options))
                }
                "{" -> {
                    popToken()
                    if (!block) {
                        while (peek(0) != null && peek(0) != "}") {
                            val inner = popToken()
                            if (inner == "event") {
                                val event = readInt(); val frame = readInt(); var options = ""
                                if (peek(0) != null && peek(0) != "}" && peek(0) != "event") options = popToken()
                                events.add(QcEvent(event, frame, options = options))
                            }
                        }
                        if (peek(0) == "}") popToken()
                    }
                }
                else -> {
                    if (token == "}" && !block) break
                    if (!token.startsWith("$") && animations.isEmpty()) animations.add(popToken()) else popToken()
                }
            }
        }

        return QcSequence(
            name = name,
            animationPaths = animations.distinct(),
            fps = fps,
            numFrames = numFrames,
            loop = loop,
            snap = snap,
            delta = delta,
            autoplay = autoplay,
            activity = activity,
            activityName = activityName,
            actWeight = actWeight,
            motionType = motionType,
            motionBone = motionBone,
            linearMovement = linearMovement,
            events = events
        )
    }

    private fun parseEventOptions(pop: () -> String, peek: () -> String?): String {
        val parts = ArrayList<String>()
        while (peek() != null && peek() != "}") parts.add(pop())
        return parts.joinToString(" ")
    }

    fun controllerType(token: String): Int = when (token.lowercase()) {
        "x" -> 0x0001
        "y" -> 0x0002
        "z", "mouth" -> 0x0004
        "xr", "ax" -> 0x0008
        "yr", "ay" -> 0x0010
        "zr", "az" -> 0x0020
        "lx" -> 0x0040
        "ly" -> 0x0080
        "lz" -> 0x0100
        "lxr" -> 0x0200
        "lyr" -> 0x0400
        "lzr" -> 0x0800
        "lm", "linear" -> 0x1000
        "lq", "quadratic" -> 0x2000
        "reserved" -> 0x4000
        else -> token.toIntOrNull() ?: 0x0001
    }

    fun activityValue(name: String): Int = activities.indexOf(name.uppercase()).coerceAtLeast(0)

    fun tokenize(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c.isWhitespace()) { i++; continue }
            if (c == ';') { while (i < text.length && text[i] != '\n') i++; continue }
            if (c == '/' && i + 1 < text.length && text[i + 1] == '/') { while (i < text.length && text[i] != '\n') i++; continue }
            if (c == '/' && i + 1 < text.length && text[i + 1] == '*') {
                i += 2
                while (i + 1 < text.length && !(text[i] == '*' && text[i + 1] == '/')) i++
                i = minOf(text.length, i + 2); continue
            }
            if (c == '"') {
                i++
                val sb = StringBuilder()
                while (i < text.length) {
                    val ch = text[i]
                    if (ch == '"') { i++; break }
                    if (ch == '\\' && i + 1 < text.length) {
                        i++
                        sb.append(when (val e = text[i]) { 'n' -> '\n'; 'r' -> '\r'; 't' -> '\t'; else -> e })
                        i++
                    } else { sb.append(ch); i++ }
                }
                out.add(sb.toString()); continue
            }
            if (c == '{' || c == '}') { out.add(c.toString()); i++; continue }
            val start = i
            while (i < text.length && !text[i].isWhitespace() && text[i] != '{' && text[i] != '}' && text[i] != ';') i++
            out.add(text.substring(start, i))
        }
        return out
    }

    private val activities = arrayOf(
        "ACT_RESET", "ACT_IDLE", "ACT_GUARD", "ACT_WALK", "ACT_RUN", "ACT_FLY", "ACT_SWIM",
        "ACT_HOP", "ACT_LEAP", "ACT_FALL", "ACT_LAND", "ACT_STRAFE_LEFT", "ACT_STRAFE_RIGHT",
        "ACT_ROLL_LEFT", "ACT_ROLL_RIGHT", "ACT_TURN_LEFT", "ACT_TURN_RIGHT", "ACT_CROUCH",
        "ACT_CROUCHIDLE", "ACT_STAND", "ACT_USE", "ACT_SIGNAL1", "ACT_SIGNAL2", "ACT_SIGNAL3",
        "ACT_TWITCH", "ACT_COWER", "ACT_SMALL_FLINCH", "ACT_BIG_FLINCH", "ACT_RANGE_ATTACK1",
        "ACT_RANGE_ATTACK2", "ACT_MELEE_ATTACK1", "ACT_MELEE_ATTACK2", "ACT_RELOAD", "ACT_ARM",
        "ACT_DISARM", "ACT_EAT", "ACT_DIESIMPLE", "ACT_DIEBACKWARD", "ACT_DIEFORWARD",
        "ACT_DIEVIOLENT", "ACT_BARNACLE_HIT", "ACT_BARNACLE_PULL", "ACT_BARNACLE_CHOMP",
        "ACT_BARNACLE_CHEW", "ACT_SLEEP", "ACT_INSPECT_FLOOR", "ACT_INSPECT_WALL", "ACT_IDLE_ANGRY",
        "ACT_WALK_HURT", "ACT_RUN_HURT", "ACT_HOVER", "ACT_GLIDE", "ACT_FLY_LEFT", "ACT_FLY_RIGHT",
        "ACT_DETECT_SCENT", "ACT_SNIFF", "ACT_BITE", "ACT_THREAT_DISPLAY", "ACT_FEAR_DISPLAY",
        "ACT_EXCITED", "ACT_SPECIAL_ATTACK1", "ACT_SPECIAL_ATTACK2", "ACT_COMBAT_IDLE",
        "ACT_WALK_SCARED", "ACT_RUN_SCARED", "ACT_VICTORY_DANCE", "ACT_DIE_HEADSHOT",
        "ACT_DIE_CHESTSHOT", "ACT_DIE_GUTSHOT", "ACT_DIE_BACKSHOT", "ACT_FLINCH_HEAD",
        "ACT_FLINCH_CHEST", "ACT_FLINCH_STOMACH", "ACT_FLINCH_LEFTARM", "ACT_FLINCH_RIGHTARM",
        "ACT_FLINCH_LEFTLEG", "ACT_FLINCH_RIGHTLEG"
    )
}
