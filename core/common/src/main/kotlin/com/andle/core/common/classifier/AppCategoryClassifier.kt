package com.andle.core.common.classifier

import com.andle.core.common.model.AppCategory

/**
 * Classifies installed applications into App Library categories using
 * the platform-provided category, a curated package map and package/label keywords.
 */
object AppCategoryClassifier {

    const val PLATFORM_UNDEFINED = 0
    const val PLATFORM_GAME = 1
    const val PLATFORM_AUDIO = 2
    const val PLATFORM_VIDEO = 3
    const val PLATFORM_IMAGE = 4
    const val PLATFORM_SOCIAL = 5
    const val PLATFORM_NEWS = 6
    const val PLATFORM_MAPS = 7
    const val PLATFORM_PRODUCTIVITY = 8
    const val PLATFORM_ACCESSIBILITY = 9

    private val exact: Map<String, AppCategory> = mapOf(
        // Communication
        "com.whatsapp" to AppCategory.COMMUNICATION,
        "com.whatsapp.w4b" to AppCategory.COMMUNICATION,
        "org.telegram.messenger" to AppCategory.COMMUNICATION,
        "org.thoughtcrime.securesms" to AppCategory.COMMUNICATION,
        "com.signal" to AppCategory.COMMUNICATION,
        "com.viber.voip" to AppCategory.COMMUNICATION,
        "jp.naver.line.android" to AppCategory.COMMUNICATION,
        "com.tencent.mm" to AppCategory.COMMUNICATION,
        "com.kakao.talk" to AppCategory.COMMUNICATION,
        "com.imo.android.imoim" to AppCategory.COMMUNICATION,
        "com.google.android.apps.messaging" to AppCategory.COMMUNICATION,
        "com.android.mms" to AppCategory.COMMUNICATION,
        "com.samsung.android.messaging" to AppCategory.COMMUNICATION,
        "com.android.dialer" to AppCategory.COMMUNICATION,
        "com.google.android.dialer" to AppCategory.COMMUNICATION,
        "com.android.contacts" to AppCategory.COMMUNICATION,
        "com.google.android.contacts" to AppCategory.COMMUNICATION,
        "com.samsung.android.dialer" to AppCategory.COMMUNICATION,
        "us.zoom.videomeetings" to AppCategory.COMMUNICATION,
        "com.google.android.apps.tachyon" to AppCategory.COMMUNICATION,
        "com.skype.raider" to AppCategory.COMMUNICATION,
        "com.microsoft.teams" to AppCategory.PRODUCTIVITY,
        // Social
        "com.instagram.android" to AppCategory.SOCIAL,
        "com.facebook.katana" to AppCategory.SOCIAL,
        "com.facebook.lite" to AppCategory.SOCIAL,
        "com.facebook.orca" to AppCategory.SOCIAL,
        "com.zhiliaoapp.musically" to AppCategory.SOCIAL,
        "com.ss.android.ugc.trill" to AppCategory.SOCIAL,
        "com.snapchat.android" to AppCategory.SOCIAL,
        "com.twitter.android" to AppCategory.SOCIAL,
        "com.x.android" to AppCategory.SOCIAL,
        "com.reddit.frontpage" to AppCategory.SOCIAL,
        "com.linkedin.android" to AppCategory.SOCIAL,
        "com.pinterest" to AppCategory.SOCIAL,
        "com.discord" to AppCategory.SOCIAL,
        "com.zhiliaoapp.musically.go" to AppCategory.SOCIAL,
        "com.threads.android" to AppCategory.SOCIAL,
        "com.tumblr" to AppCategory.SOCIAL,
        "com.bereal.ft" to AppCategory.SOCIAL,
        // Entertainment
        "com.google.android.youtube" to AppCategory.ENTERTAINMENT,
        "com.google.android.apps.youtube.music" to AppCategory.ENTERTAINMENT,
        "com.spotify.music" to AppCategory.ENTERTAINMENT,
        "com.netflix.mediaclient" to AppCategory.ENTERTAINMENT,
        "com.amazon.avod.thirdpartyclient" to AppCategory.ENTERTAINMENT,
        "com.disney.disneyplus" to AppCategory.ENTERTAINMENT,
        "com.hulu.plus" to AppCategory.ENTERTAINMENT,
        "tv.twitch.android.app" to AppCategory.ENTERTAINMENT,
        "com.soundcloud.android" to AppCategory.ENTERTAINMENT,
        "com.deezer.android.app" to AppCategory.ENTERTAINMENT,
        "org.videolan.vlc" to AppCategory.ENTERTAINMENT,
        "com.mxtech.videoplayer.ad" to AppCategory.ENTERTAINMENT,
        "com.plexapp.android" to AppCategory.ENTERTAINMENT,
        "com.google.android.videos" to AppCategory.ENTERTAINMENT,
        "com.apple.android.music" to AppCategory.ENTERTAINMENT,
        // Productivity
        "com.google.android.gm" to AppCategory.PRODUCTIVITY,
        "com.microsoft.office.outlook" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.docs" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.docs.editors.docs" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.docs.editors.sheets" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.docs.editors.slides" to AppCategory.PRODUCTIVITY,
        "com.google.android.calendar" to AppCategory.PRODUCTIVITY,
        "com.google.android.keep" to AppCategory.PRODUCTIVITY,
        "com.notion.id" to AppCategory.PRODUCTIVITY,
        "notion.id" to AppCategory.PRODUCTIVITY,
        "com.Slack" to AppCategory.PRODUCTIVITY,
        "com.todoist" to AppCategory.PRODUCTIVITY,
        "com.trello" to AppCategory.PRODUCTIVITY,
        "com.dropbox.android" to AppCategory.PRODUCTIVITY,
        "com.microsoft.office.word" to AppCategory.PRODUCTIVITY,
        "com.microsoft.office.excel" to AppCategory.PRODUCTIVITY,
        "com.microsoft.office.powerpoint" to AppCategory.PRODUCTIVITY,
        "com.google.android.apps.translate" to AppCategory.UTILITIES,
        "com.microsoft.office.onenote" to AppCategory.PRODUCTIVITY,
        // Finance
        "com.paypal.android.p2pmobile" to AppCategory.FINANCE,
        "com.venmo" to AppCategory.FINANCE,
        "com.squareup.cash" to AppCategory.FINANCE,
        "com.revolut.revolut" to AppCategory.FINANCE,
        "com.phonepe.app" to AppCategory.FINANCE,
        "com.google.android.apps.nbu.paisa.user" to AppCategory.FINANCE,
        "com.coinbase.android" to AppCategory.FINANCE,
        "com.binance.dev" to AppCategory.FINANCE,
        "com.robinhood.android" to AppCategory.FINANCE,
        "com.plaid.link" to AppCategory.FINANCE,
        // Education
        "com.google.android.apps.classroom" to AppCategory.EDUCATION,
        "com.duolingo" to AppCategory.EDUCATION,
        "org.khanacademy.android" to AppCategory.EDUCATION,
        "com.coursera.android" to AppCategory.EDUCATION,
        "com.udemy.android" to AppCategory.EDUCATION,
        "com.quizlet.quizletandroid" to AppCategory.EDUCATION,
        "org.wikipedia" to AppCategory.EDUCATION,
        "com.amazon.kindle" to AppCategory.EDUCATION,
        "com.audible.application" to AppCategory.EDUCATION,
        // Photography
        "com.google.android.apps.photos" to AppCategory.PHOTOGRAPHY,
        "com.google.android.GoogleCamera" to AppCategory.PHOTOGRAPHY,
        "com.sec.android.app.camera" to AppCategory.PHOTOGRAPHY,
        "com.sec.android.gallery3d" to AppCategory.PHOTOGRAPHY,
        "com.adobe.lrmobile" to AppCategory.PHOTOGRAPHY,
        "com.niksoftware.snapseed" to AppCategory.PHOTOGRAPHY,
        "com.vsco.cam" to AppCategory.PHOTOGRAPHY,
        "com.canva.editor" to AppCategory.PHOTOGRAPHY,
        "com.picsart.studio" to AppCategory.PHOTOGRAPHY,
        // Utilities
        "com.android.settings" to AppCategory.UTILITIES,
        "com.google.android.deskclock" to AppCategory.UTILITIES,
        "com.sec.android.app.clockpackage" to AppCategory.UTILITIES,
        "com.google.android.calculator" to AppCategory.UTILITIES,
        "com.android.calculator2" to AppCategory.UTILITIES,
        "com.google.android.apps.maps" to AppCategory.UTILITIES,
        "com.google.android.apps.nbu.files" to AppCategory.UTILITIES,
        "com.android.documentsui" to AppCategory.UTILITIES,
        "com.google.android.apps.safetyhub" to AppCategory.UTILITIES,
        "com.sec.android.app.myfiles" to AppCategory.UTILITIES,
        "com.google.android.apps.wellbeing" to AppCategory.UTILITIES,
    )

    private val prefix: List<Pair<String, AppCategory>> = listOf(
        "com.android." to AppCategory.UTILITIES,
        "com.google.android." to AppCategory.PRODUCTIVITY,
        "com.samsung.android." to AppCategory.UTILITIES,
        "com.sec.android." to AppCategory.UTILITIES,
        "com.miui." to AppCategory.UTILITIES,
        "com.xiaomi." to AppCategory.UTILITIES,
        "com.coloros." to AppCategory.UTILITIES,
        "com.oplus." to AppCategory.UTILITIES,
        "com.transsion." to AppCategory.UTILITIES,
        "com.huawei." to AppCategory.UTILITIES,
        "com.tencent.tmgp." to AppCategory.GAMES,
        "com.supercell." to AppCategory.GAMES,
        "com.king." to AppCategory.GAMES,
        "com.ea." to AppCategory.GAMES,
        "com.gameloft." to AppCategory.GAMES,
        "com.roblox." to AppCategory.GAMES,
        "com.dts." to AppCategory.FINANCE,
        "com.android.bank" to AppCategory.FINANCE,
    )

    private val keywordRules: List<Pair<AppCategory, List<String>>> = listOf(
        AppCategory.GAMES to listOf("game", "chess", "sudoku", "puzzle", "arcade", "minecraft", "fortnite", "wordscape"),
        AppCategory.COMMUNICATION to listOf("whatsapp", "telegram", "signal", "messag", "sms", "dialer", "phone", "viber", "wechat", "line.", "zoom", "meet", "contacts", "voip", "chat"),
        AppCategory.SOCIAL to listOf("insta", "faceb", "tiktok", "snap", "twitter", "reddit", "discord", "social", "linkedin", "pinterest", "threads", "weibo", "mastodon", "bluesky"),
        AppCategory.FINANCE to listOf("bank", "pay", "wallet", "finance", "invest", "crypto", "coin", "insur", "tax", "credit", "loan", "stock", "trading"),
        AppCategory.PHOTOGRAPHY to listOf("camera", "photo", "gallery", "scanner", "scan", "lens", "selfie", "editor", "lightroom", "snapseed", "portrait"),
        AppCategory.EDUCATION to listOf("learn", "edu", "course", "school", "college", "quiz", "class", "duolingo", "wikipedia", "kindle", "dictionary", "study", "university", "math"),
        AppCategory.ENTERTAINMENT to listOf("music", "video", "movie", "cinema", "tv", "stream", "player", "podcast", "radio", "netflix", "youtube", "spotify", "series", "anime"),
        AppCategory.PRODUCTIVITY to listOf("note", "doc", "sheet", "slide", "office", "mail", "inbox", "calendar", "todo", "task", "notion", "slack", "team", "drive", "file", "translat", "agenda", "planner"),
        AppCategory.UTILITIES to listOf("setting", "calc", "clock", "weather", "tool", "util", "keyboard", "flash", "compass", "recorder", "measure", "cleaner", "vpn", "browser", "map", "alarm", "timer"),
    )

    fun classify(packageName: String, label: String = "", platformCategory: Int = PLATFORM_UNDEFINED): AppCategory {
        val pkg = packageName.lowercase()
        val lbl = label.lowercase()

        exact[pkg]?.let { return it }

        val packageNameLower = packageName
        prefix.firstOrNull { packageNameLower.startsWith(it.first) }?.let { return it.second }

        platformCategoryToCategory(platformCategory)?.let { return it }

        // Label keywords are more reliable than generic package hints.
        keywordRules.forEach { (category, words) ->
            if (words.any { lbl.contains(it) }) return category
        }
        keywordRules.forEach { (category, words) ->
            if (words.any { pkg.contains(it.replace(" ", "")) }) return category
        }
        return AppCategory.OTHER
    }

    private fun platformCategoryToCategory(platformCategory: Int): AppCategory? = when (platformCategory) {
        PLATFORM_GAME -> AppCategory.GAMES
        PLATFORM_AUDIO, PLATFORM_VIDEO -> AppCategory.ENTERTAINMENT
        PLATFORM_IMAGE -> AppCategory.PHOTOGRAPHY
        PLATFORM_SOCIAL -> AppCategory.SOCIAL
        PLATFORM_MAPS -> AppCategory.UTILITIES
        PLATFORM_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
        PLATFORM_ACCESSIBILITY -> AppCategory.UTILITIES
        else -> null
    }
}
