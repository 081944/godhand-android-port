package com.owaissseeee.godhand.ui

import java.util.Locale

/**
 * Chinese localization dictionary for all God Hand techniques (114) and Roulette moves (31).
 * Any unrecognized or modded move name falls back to the original in-game text.
 */
object GodHandMoveNamesZh {

    /**
     * Exact SLUS-21503 ID-indexed Chinese names for all 114 techniques (0..113).
     * Works identically on US English, RC9 Chinese, and modded ROMs without depending on RDRAM font encoding.
     */
    private val moveNamesById: Array<String> = arrayOf(
        "左刺拳 1",         // 0: Left Jab 1
        "左刺拳 2",         // 1: Left Jab 2
        "左刺拳 3",         // 2: Left Jab 3
        "音速刺拳 1",       // 3: Mach Speed Jab 1
        "直拳 1",           // 4: Straight 1
        "直拳 2",           // 5: Straight 2
        "直拳 3",           // 6: Straight 3
        "长直拳 1",         // 7: Long Straight 1
        "长直拳 2",         // 8: Long Straight 2
        "长直拳 3",         // 9: Long Straight 3
        "左勾拳 1",         // 10: Left Hook 1
        "左勾拳 2",         // 11: Left Hook 2
        "左勾拳 3",         // 12: Left Hook 3
        "上勾拳 1",         // 13: Uppercut 1
        "上勾拳 2",         // 14: Uppercut 2
        "上勾拳 3",         // 15: Uppercut 3
        "手刀",             // 16: Chop
        "回旋肘击 1",       // 17: Elbow Spin 1
        "回旋肘击 2",       // 18: Elbow Spin 2
        "回旋肘击 3",       // 19: Elbow Spin 3
        "快还钱",           // 20: Pay Up
        "赶紧还钱",         // 21: Really Pay Up
        "立刻还钱!",        // 22: Pay Up NOW!
        "霸王巴掌",         // 23: Pimp Hand
        "霸王耳光",         // 24: Pimp Smack
        "神之耳光",         // 25: Godly Smack
        "低踢 1",           // 26: Low Kick 1
        "低踢 2",           // 27: Low Kick 2
        "神之低踢",         // 28: Godly Low Kick
        "右回旋踢 1",       // 29: Right Roundhouse 1
        "右回旋踢 2",       // 30: Right Roundhouse 2
        "右回旋踢 3",       // 31: Right Roundhouse 3
        "左回旋踢",         // 32: Left Roundhouse
        "回旋反手拳",       // 33: Spinning Backfist
        "反手拳 1",         // 34: Backfist Strike 1
        "二连回旋踢",       // 35: Double Spin Kick
        "骡子后踢",         // 36: Mule Kick
        "高位侧踢 1",       // 37: High Side Kick 1
        "翻滚后蹬",         // 38: Rolling Sobat
        "重摆拳 1",         // 39: Haymaker 1
        "高踢",             // 40: High Kick
        "膝撞",             // 41: Knee Strike
        "高位弹踢",         // 42: High Snap Kick
        "三连侧踢",         // 43: Triple Side Kick
        "飞身三连踢",       // 44: Flying Triple
        "后撤踢",           // 45: Step Back Kick
        "正义铁拳",         // 46: Fist of Justice
        "反身扫腿",         // 47: Reverse Sweep
        "转身回旋踢",       // 48: Back Roundhouse
        "回旋后蹬",         // 49: Spinning Sobat
        "空翻踢",           // 50: Somersault
        "左右连拳",         // 51: One-Two Punch
        "桶滚飞踢",         // 52: Barrel Roll Kick
        "达人后蹬",         // 53: Expert Sobat
        "冲刺后蹬",         // 54: Dashing Sobat
        "撑地飞踢",         // 55: Hand Plant Kick
        "高十字踢",         // 56: High Cross Kick
        "飞膝",             // 57: Flying Knee
        "旋风肘击",         // 58: Elbow Vortex
        "前臂猛击 1",       // 59: Forearm Smash 1
        "碎岩掌",           // 60: Palm Smash
        "反身地狱踢",       // 61: Reverse Hell Kick
        "二连弹踢",         // 62: Double Snap Kick
        "甜蜜连击",         // 63: Sugar Gene Combo
        "浮蝶步拳",         // 64: Floating Butterfly
        "毒蜂刺拳",         // 65: Stinging Bee
        "连环快拳",         // 66: Punch Rush
        "下巴重击",         // 67: Chin Music
        "无敌铁拳",         // 68: Invincible Fist
        "右高膝撞",         // 69: Right High Knee
        "醉拳旋身",         // 70: Drunken Twist
        "醉拳 1",           // 71: Drunken Fist 1
        "醉拳扫腿",         // 72: Drunken Sweep
        "点脚踢",           // 73: Toe Touch Kick
        "醉倒击",           // 74: Drunken Fall
        "踵落",             // 75: Heel Drop
        "侧身扫击",         // 76: Side Swipe
        "碎颚拳",           // 77: Chin Rocker
        "火箭上勾拳",       // 78: Rocket Uppercut
        "过顶重击",         // 79: Overhead Blow
        "踏步重拳",         // 80: Stomping Fist
        "右龙卷拳",         // 81: Right Twister
        "左龙卷拳",         // 82: Left Twister
        "半月踢",           // 83: Half Moon Kick
        "破防拳 1",         // 84: Guard Breaker 1
        "蓄力拳 1",         // 85: Charged Punch 1
        "短上勾拳 1",       // 86: Short Uppercut 1
        "短上勾拳 2",       // 87: Short Uppercut 2
        "短上勾拳 3",       // 88: Short Uppercut 3
        "右勾拳 1",         // 89: Right Hook 1
        "右勾拳 2",         // 90: Right Hook 2
        "右勾拳 3",         // 91: Right Hook 3
        "老奶奶巴掌",       // 92: Granny Smacker
        "好人爆裂拳",       // 93: Yes Man Kablaam
        "神之刺拳",         // 94: Jab Of God
        "神之直拳",         // 95: Godly Straight
        "神之勾拳",         // 96: God Hook
        "神之上勾拳",       // 97: God Uppercut
        "神之手刀",         // 98: Godly Chop
        "神之铁拳",         // 99: Fist of God
        "高位侧踢 2",       // 100: High Side Kick 2
        "高位侧踢 3",       // 101: High Side Kick 3
        "音速刺拳 2",       // 102: Mach Speed Jab 2
        "前臂猛击 2",       // 103: Forearm Smash 2
        "重摆拳 2",         // 104: Haymaker 2
        "神之重摆拳",       // 105: Haymaker of God
        "破防拳 2",         // 106: Guard Breaker 2
        "神之破防",         // 107: God Breaker
        "反手拳 2",         // 108: Backfist Strike 2
        "醉拳 2",           // 109: Drunken Fist 2
        "蓄力拳 2",         // 110: Charged Punch 2
        "蓄力拳 3",         // 111: Charged Punch 3
        "蓄力拳 4",         // 112: Charged Punch 4
        "神之蓄力拳"        // 113: God Charged Punch
    )

    /**
     * Exact SLUS-21503 ID-indexed Chinese names for all 31 God Roulette moves (0..30).
     */
    private val wheelNamesById: Array<String> = arrayOf(
        "神力充能",         // 0: GOD CHARGE
        "神圣重击",         // 1: DIVINE SMASH
        "神之践踏",         // 2: GOD STOMP
        "神之炸弹",         // 3: LA BOMBA
        "雏菊斩",           // 4: DAISY CUTTER
        "神龙飞踢",         // 5: DRAGON KICK
        "少林气功波",       // 6: SHAOLIN BLAST
        "碎蛋踢",           // 7: BALL BUSTER
        "禅意复苏",         // 8: ZEN REVIVAL
        "开悟",             // 9: ENLIGHTENMENT
        "百裂拳",           // 10: 100 FISTS
        "平底锅重击",       // 11: DEAD PAN
        "新月斩踢",         // 12: CRESCENT KICK
        "断头蹴",           // 13: HEAD SLICER
        "冲击波",           // 14: SHOCKWAVE
        "下跪求饶",         // 15: GROVEL
        "寸劲",             // 16: ONE INCH PUNCH
        "神之本垒打",       // 17: HOME RUN GOD
        "功夫桑巴",         // 18: KUNG FU SAMBA
        "功夫探戈",         // 19: KUNG FU TANGO
        "眩晕重击",         // 20: DISCOMBOBULATOR
        "踩脸连踏",         // 21: FACE RUNNER
        "台风旋踢",         // 22: TYPHOON KICK
        "暴投重击",         // 23: WILD PITCH
        "双少林气功波",     // 24: DOUBLE SHAOLIN
        "锁链猛拽",         // 25: CHAIN YANKER
        "神圣重击 2",       // 26: DIVINE SMASH 2
        "神之践踏 2",       // 27: GOD STOMP 2
        "神之炸弹 2",       // 28: LA BOMBA 2
        "冲击波 2",         // 29: SHOCKWAVE 2
        "神之灵魂"          // 30: SPIRIT OF GOD
    )

    fun byMoveId(moveId: Int): String? = moveNamesById.getOrNull(moveId)

    fun byWheelMoveId(wheelMoveId: Int): String? = wheelNamesById.getOrNull(wheelMoveId)

    private val zhMap: Map<String, String> = mapOf(
        // --- Core Punches & Jabs ---
        "jab" to "刺拳",
        "left jab" to "左刺拳",
        "right jab" to "右刺拳",
        "straight" to "直拳",
        "left straight" to "左直拳",
        "right straight" to "右直拳",
        "hook" to "勾拳",
        "left hook" to "左勾拳",
        "right hook" to "右勾拳",
        "uppercut" to "上勾拳",
        "left uppercut" to "左上勾拳",
        "right uppercut" to "右上勾拳",
        "high hook" to "高位勾拳",
        "low hook" to "低位勾拳",
        "body blow" to "击腹拳",
        "body hook" to "击腹勾拳",
        "solar plexus" to "心窝重击",
        "backfist" to "反手拳",
        "back fist" to "反手拳",
        "spinning backfist" to "回旋反手拳",
        "spinning back fist" to "回旋反手拳",
        "double backfist" to "双回旋反手拳",
        "hammer" to "重锤拳",
        "hammer fist" to "铁锤拳",
        "sledgehammer" to "大锤重击",
        "chop" to "手刀",
        "karate chop" to "空手道手刀",
        "judo chop" to "柔道手刀",
        "knife hand" to "手刀斩",
        "palm" to "掌击",
        "palm strike" to "推掌",
        "palm smash" to "碎岩掌",
        "iron palm" to "铁砂掌",
        "double palm" to "双推掌",
        "twin palm" to "双掌击",
        "chin music" to "下巴重击",
        "haymaker" to "重摆拳",
        "overhand" to "过顶重拳",
        "overhand right" to "右过顶重拳",
        "lunging straight" to "突进直拳",
        "lunging punch" to "突进拳",
        "stepping straight" to "踏步直拳",
        "dash straight" to "冲刺直拳",
        "charged punch" to "蓄力拳",
        "charge punch" to "蓄力重拳",
        "power punch" to "强力拳",
        "heavy punch" to "重拳",
        "god jab" to "神之刺拳",
        "god straight" to "神之直拳",
        "god hook" to "神之勾拳",
        "god uppercut" to "神之上勾拳",
        "god smash" to "神之重击",
        "god blow" to "神之重拳",
        "god punch" to "神之拳",
        "god palm" to "神之掌",
        "god chop" to "神之手刀",
        "god elbow" to "神之肘击",
        "god knee" to "神之膝撞",
        "god kick" to "神之踢",
        "mach jab" to "音速刺拳",
        "mach straight" to "音速直拳",
        "mach punch" to "音速拳",
        "mach upper" to "音速上勾拳",
        "lightning jab" to "闪电刺拳",
        "lightning punch" to "闪电拳",
        "triple jab" to "三连刺拳",
        "double jab" to "二连刺拳",
        "double punch" to "二连拳",
        "double uppercut" to "二连上勾拳",
        "double hook" to "二连勾拳",
        "drunken punch" to "醉拳",
        "drunken fist" to "醉拳连击",
        "drunken twist" to "醉拳旋身",
        "drunken fall" to "醉倒击",
        "drunken sweep" to "醉拳扫腿",
        "drunken kick" to "醉踢",
        "yes man kablaam" to "好人爆裂拳",
        "yes-man kablaam" to "好人爆裂拳",
        "guard breaker" to "破防拳",
        "guard break" to "破防重击",
        "reverse sweep" to "反身扫腿",
        "sweep" to "扫堂腿",
        "low sweep" to "低扫腿",
        "spin sweep" to "回旋扫腿",
        "spinning sweep" to "回旋扫堂腿",
        "elbow" to "肘击",
        "elbow strike" to "重肘击",
        "elbow smash" to "碎骨肘",
        "spinning elbow" to "回旋肘击",
        "back elbow" to "后顶肘",
        "shoulder" to "铁山靠",
        "shoulder charge" to "肩撞",
        "shoulder tackle" to "肩冲撞",
        "headbutt" to "头槌",
        "head butt" to "头槌",
        "forearm" to "小臂重击",
        "forearm smash" to "前臂猛击",
        "lariat" to "套索重击",
        "clothesline" to "晾衣绳重击",
        "bitch slap" to "扇耳光",
        "slap" to "巴掌",
        "double slap" to "左右开弓",
        "granny smacker" to "老奶奶巴掌",
        "pimp hand" to "霸王巴掌",
        "pimp slap" to "霸王耳光",
        "forehand" to "正手抽击",
        "backhand" to "反手抽击",
        "upper" to "上勾拳",
        "short upper" to "短距上勾",
        "short uppercut" to "短上勾拳",
        "long upper" to "长距上勾",
        "rising upper" to "升龙上勾",
        "rising uppercut" to "升龙上勾拳",
        "dragon punch" to "升龙拳",
        "shoryuken" to "升龙拳",
        "tiger uppercut" to "猛虎上勾拳",
        "corkscrew" to "螺旋拳",
        "corkscrew punch" to "螺旋直拳",
        "corkscrew blow" to "螺旋重击",
        "tornado punch" to "旋风拳",
        "hurricane punch" to "飓风拳",
        "cyclone punch" to "龙卷拳",
        "meteor punch" to "流星拳",
        "megaton punch" to "百万吨重拳",
        "dynamite punch" to "炸药重拳",
        "atomic punch" to "原子重拳",
        "sonic punch" to "音爆拳",
        "fury punch" to "狂怒拳",
        "furious punch" to "暴怒重拳",
        "wild punch" to "狂野重拳",
        "crazy punch" to "疯狂重拳",
        "dirty punch" to "阴险拳",
        "low punch" to "低位拳",
        "low blow" to "下阴重击",
        "groin punch" to "碎蛋拳",
        "stomach punch" to "腹部重拳",
        "gut punch" to "击腹重拳",
        "liver blow" to "击肝重拳",
        "kidney punch" to "击肾拳",
        "jawbreaker" to "碎颚拳",
        "jaw breaker" to "碎颚拳",
        "facebreaker" to "破面拳",
        "nosebreaker" to "碎鼻拳",
        "skullcracker" to "碎颅拳",
        "brain buster" to "碎脑拳",
        "knuckle duster" to "铁指虎重击",
        "one inch punch" to "寸拳",
        "one-inch punch" to "寸拳",
        "half inch punch" to "半寸拳",
        "iron fist" to "铁拳",
        "steel fist" to "钢拳",
        "golden fist" to "黄金铁拳",
        "fist of justice" to "正义铁拳",
        "fist of fury" to "精武铁拳",
        "divine smash" to "神圣粉碎",
        "mighty blow" to "全力重击",
        "power blow" to "强力重击",
        "super blow" to "超级重击",
        "killer blow" to "必杀重击",
        "finishing blow" to "终结重击",
        "counter punch" to "反击拳",
        "cross counter" to "交叉反击",
        "left cross" to "左交叉拳",
        "right cross" to "右交叉拳",
        "cross" to "交叉拳",
        "left swing" to "左摆拳",
        "right swing" to "右摆拳",
        "swing" to "摆拳",
        "wide swing" to "大摆拳",
        "wild swing" to "狂野摆拳",
        "double fist" to "双拳合击",
        "double hammer" to "双铁锤",
        "double axe" to "双斧重击",
        "double axe handle" to "双斧下劈",
        "sledge" to "大锤击",
        "smash" to "重砸",
        "crash" to "崩拳",
        "crusher" to "粉碎拳",
        "buster" to "爆裂拳",
        "breaker" to "破坏拳",
        "launcher" to "浮空拳",
        "launch upper" to "浮空上勾",
        "launch kick" to "浮空踢",
        "pop up" to "挑空拳",
        "stinger" to "毒刺突击",
        "viper strike" to "毒蛇突刺",
        "cobra strike" to "眼镜蛇突刺",
        "eagle claw" to "鹰爪击",
        "tiger claw" to "虎爪击",
        "dragon claw" to "龙爪击",
        "mantis strike" to "螳螂拳",
        "crane kick" to "白鹤踢",

        // --- Kicks & Knees ---
        "kick" to "踢击",
        "front kick" to "前踢",
        "side kick" to "侧踢",
        "high kick" to "高踢",
        "low kick" to "低踢",
        "mid kick" to "中段踢",
        "middle kick" to "中段踢",
        "high side kick" to "高段侧踢",
        "low side kick" to "低段侧踢",
        "roundhouse" to "回旋踢",
        "roundhouse kick" to "回旋踢",
        "high roundhouse" to "高位回旋踢",
        "low roundhouse" to "低位回旋踢",
        "back kick" to "后踢",
        "spinning back kick" to "转身侧踹",
        "spin kick" to "回旋踢",
        "spinning kick" to "旋风踢",
        "heel kick" to "脚跟踢",
        "axe kick" to "下劈踢",
        "heel drop" to "踵落",
        "crescent kick" to "新月踢",
        "hook kick" to "勾踢",
        "wheel kick" to "风车踢",
        "tornado kick" to "龙卷踢",
        "hurricane kick" to "飓风踢",
        "flash kick" to "倒挂金钩",
        "somersault" to "空翻踢",
        "somersault kick" to "空翻踢",
        "backflip kick" to "后空翻踢",
        "drop kick" to "飞身双踢",
        "dropkick" to "飞身双踢",
        "flying kick" to "飞踢",
        "jump kick" to "跳踢",
        "jumping kick" to "跃起踢",
        "double kick" to "二连踢",
        "triple kick" to "三连踢",
        "multi kick" to "连续踢",
        "machine gun kick" to "机关枪连踢",
        "lightning kick" to "闪电连踢",
        "stamp kick" to "踏踢",
        "stomp" to "践踏",
        "stomp kick" to "重踏",
        "shin kick" to "踢胫骨",
        "knee" to "膝撞",
        "knee strike" to "顶膝",
        "flying knee" to "飞膝",
        "jumping knee" to "跃起飞膝",
        "double knee" to "双膝撞",
        "groin kick" to "踢裆",
        "nutcracker" to "碎蛋踢",
        "reverse kick" to "反身踢",
        "snap kick" to "弹踢",
        "thrust kick" to "踹击",
        "push kick" to "蹬踢",
        "mule kick" to "驴踢",
        "donkey kick" to "后蹬踢",
        "scorpion kick" to "蝎子踢",
        "bicycle kick" to "无影脚",
        "shadow kick" to "影踢",
        "dragon kick" to "神龙踢",
        "tiger kick" to "猛虎踢",
        "phoenix kick" to "凤凰踢",
        "divine kick" to "神圣踢",
        "high heel kick" to "高跟踢",
        "heel sweep" to "脚跟扫腿",
        "breakdance" to "霹雳舞踢",
        "windmill" to "大风车",
        "headspin" to "头转踢",
        "handstand kick" to "倒立踢",
        "cartwheel kick" to "侧翻踢",
        "scissor kick" to "剪刀脚",
        "scissors kick" to "剪刀脚",
        "split kick" to "劈叉踢",
        "spinkick" to "回旋踢",

        // --- Specific Iconic God Hand Techniques ---
        "right jab 2" to "右刺拳2",
        "left jab 2" to "左刺拳2",
        "fast jab" to "疾风刺拳",
        "quick jab" to "快刺拳",
        "long straight" to "远距直拳",
        "short straight" to "短距直拳",
        "fast straight" to "疾风直拳",
        "left upper" to "左上勾拳",
        "right upper" to "右上勾拳",
        "left low kick" to "左低踢",
        "right low kick" to "右低踢",
        "left high kick" to "左高踢",
        "right high kick" to "右高踢",
        "left roundhouse" to "左回旋踢",
        "right roundhouse" to "右回旋踢",
        "reverse hook" to "反手勾拳",
        "reverse upper" to "反手上勾",
        "reverse punch" to "反手拳",
        "reverse elbow" to "反身肘击",
        "reverse palm" to "反手掌击",
        "reverse chop" to "反手手刀",
        "spin backfist" to "回旋反手拳",
        "spin hook" to "回旋勾拳",
        "spin upper" to "回旋上勾",
        "spin palm" to "回旋掌",
        "spin elbow" to "回旋肘",
        "double spin" to "双重回旋",
        "charge hook" to "蓄力勾拳",
        "charge upper" to "蓄力上勾",
        "charge kick" to "蓄力踢",
        "charge palm" to "蓄力掌",
        "guard crush" to "破防崩击",
        "armor break" to "破甲击",
        "sweep kick" to "扫腿",
        "low sweep kick" to "低扫腿",
        "high sweep" to "高扫腿",
        "triple punch" to "三连拳",
        "combo punch" to "连击拳",
        "rapid punch" to "疾风连拳",
        "rapid jab" to "疾风刺拳",
        "pummel" to "乱打",
        "flurry" to "狂风暴雨",
        "rush punch" to "突进连拳",
        "step kick" to "踏步踢",
        "dash kick" to "冲刺踢",
        "sliding kick" to "滑铲踢",
        "slide kick" to "滑铲",
        "dive kick" to "俯冲踢",
        "air kick" to "空中踢",
        "rising kick" to "升空踢",
        "falling kick" to "落雷踢",
        "thunder kick" to "雷霆踢",
        "fire kick" to "烈焰踢",
        "flame punch" to "烈焰拳",
        "thunder punch" to "雷霆拳",
        "shock punch" to "震荡拳",
        "quake punch" to "地震拳",

        // --- All 31 Roulette / God Reel Moves ---
        "grovel" to "磕头求饶",
        "god stomp" to "神之践踏",
        "daisy cutter" to "雏菊收割机",
        "ball buster" to "碎蛋脚",
        "spanking" to "打屁股",
        "pummel" to "乱打",
        "chain yanker" to "锁链拉扯",
        "head slicer" to "断头斩",
        "shockwave" to "冲击波",
        "shock wave" to "冲击波",
        "100 fists" to "百裂拳",
        "hundred fists" to "百裂拳",
        "shaolin blast" to "少林气功炮",
        "dragon kick" to "神龙踢",
        "la bomba" to "炸弹摔",
        "wild pitch" to "狂野暴投",
        "home run god" to "神之全垒打",
        "typhoon kick" to "台风踢",
        "kung fu tango" to "功夫探戈",
        "panther dash" to "黑豹冲刺",
        "heaven smash" to "天界粉碎",
        "heavenly smash" to "天界粉碎",
        "zen revival" to "禅意复苏",
        "taunt" to "挑衅",
        "provoke" to "挑衅",
        "yes man kablaam!" to "好人爆裂拳!",
        "god hand" to "神之手",
        "double god hand" to "双神之手",
        "fist of god" to "神之铁拳",
        "wrath of god" to "神之怒",
        "hand of god" to "神之手",
        "roulette" to "神之轮盘",
        "headbutt" to "铁头功",
        "super pummel" to "超级乱打",
        "megaton" to "百万吨重击",
        "rocket punch" to "火箭拳",
        "fireball" to "火球术",
        "tornado" to "龙卷风",
        "earthquake" to "大地震",
        "lightning" to "天雷",
        "meteor" to "陨石冲击",
        "starlight" to "星光爆裂",
        "final flash" to "终极闪光",
        "big bang" to "大爆炸",
        "palm thrust" to "排云掌",
        "half moon kick" to "半月踢",
        "moon kick" to "月牙踢",
        "crescent" to "新月斩",
        "slice" to "斩击",
        "uppercut!" to "升龙上勾!",
        "kablaam" to "爆裂拳",
        "kablaam!" to "爆裂拳!",
        "blast" to "气功炮",
        "stomp!" to "神之践踏!",
        "smack" to "重拍",
        "slap!" to "神之巴掌!"
    )

    // Word-level fallback fragments for compound move names not explicitly listed above
    private val wordFallback: List<Pair<String, String>> = listOf(
        "double " to "双",
        "triple " to "三连",
        "spinning " to "回旋",
        "spin " to "回旋",
        "reverse " to "反身",
        "flying " to "飞身",
        "jumping " to "跃起",
        "jump " to "跳",
        "high " to "高位",
        "low " to "低位",
        "mid " to "中段",
        "left " to "左",
        "right " to "右",
        "fast " to "疾风",
        "quick " to "快",
        "heavy " to "重",
        "super " to "超级",
        "hyper " to "超绝",
        "ultra " to "究极",
        "god " to "神之",
        "dragon " to "神龙",
        "tiger " to "猛虎",
        "drunken " to "醉",
        "charge " to "蓄力",
        "charged " to "蓄力",
        "dash " to "冲刺",
        "step " to "踏步",
        "back " to "后",
        "front " to "前",
        "side " to "侧",
        "guard " to "破防",
        "roundhouse" to "回旋踢",
        "uppercut" to "上勾拳",
        "upper" to "上勾",
        "straight" to "直拳",
        "backfist" to "反手拳",
        "hammer" to "铁锤",
        "hook" to "勾拳",
        "jab" to "刺拳",
        "punch" to "拳",
        "fist" to "拳",
        "palm" to "掌",
        "chop" to "手刀",
        "elbow" to "肘击",
        "knee" to "膝撞",
        "kick" to "踢",
        "sweep" to "扫腿",
        "stomp" to "践踏",
        "slap" to "巴掌",
        "blow" to "重击",
        "smash" to "粉碎",
        "strike" to "击",
        "breaker" to "破坏",
        "buster" to "爆裂",
        "blast" to "气功炮",
        "dash" to "冲刺",
        "tackle" to "冲撞",
        "crash" to "崩击",
        "slash" to "斩",
        "slice" to "斩"
    )

    fun translate(english: String): String {
        val trimmed = english.trim()
        if (trimmed.isEmpty()) return ""
        val key = trimmed.lowercase(Locale.ROOT)
        zhMap[key]?.let { return it }

        // Try stripping trailing exclamation / punctuation
        val stripped = key.trimEnd('!', '.', ' ')
        zhMap[stripped]?.let { return it }

        // Try stripping trailing number suffix like "Jab 2" -> "刺拳 2"
        val lastSpace = stripped.lastIndexOf(' ')
        if (lastSpace > 0) {
            val suffix = stripped.substring(lastSpace + 1)
            if (suffix.all { it.isDigit() }) {
                val base = stripped.substring(0, lastSpace)
                zhMap[base]?.let { return "$it$suffix" }
            }
        }

        // Compose from known martial arts terms if at least one core noun matches
        var result = stripped
        var replaced = false
        for ((en, zh) in wordFallback) {
            if (result.contains(en)) {
                result = result.replace(en, zh)
                replaced = true
            }
        }
        // Only use composed translation if no ASCII letters remain
        if (replaced && result.none { it in 'a'..'z' }) {
            return result.replace(" ", "")
        }

        return trimmed
    }
}
