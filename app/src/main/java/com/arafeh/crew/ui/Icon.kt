package com.arafeh.crew.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Crew's own line icons, 24 by 24, from the design. The lines are as thick on small ones as on big ones. */
enum class Icon(private val path: String) {
    Inbox("M4 13l2.5-8h11L20 13v6H4zM4 13h5l1 2.500h4L15 13h5"),
    Board("M4 5h4.500v14H4zM9.800 5h4.500v9H9.800zM15.500 5H20v11h-4.500z"),
    Pull("M7 8.500v7M7 8.500a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM7 19.500a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM17 19.500a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM17 15.500V9a2.500 2.500 0 0 0-2.500-2.500H11.500M13.500 4.500l-2 2 2 2"),
    Run("M8 5.500v13l10.500-6.500z"),
    Claude("M12 4v16M4 12h16M6.300 6.300l11.400 11.400M17.700 6.300 6.300 17.700"),
    Back("M15 5l-7 7 7 7"),
    Find("M17 10.500a6.500 6.500 0 1 1-13 0 6.500 6.500 0 0 1 13 0zM15.300 15.300 20 20"),
    Plus("M12 5v14M5 12h14"),
    Check("M5 12.500l4.500 4.500L19 7"),
    Close("M6 6l12 12M18 6 6 18"),
    More("M12 5.500h.01M12 12h.01M12 18.500h.01"),
    Down("M7 10l5 5 5-5"),
    Next("M9 6l6 6-6 6"),
    Up("M12 19V5M6 11l6-6 6 6"),
    Stop("M7 7h10v10H7z"),
    Camera("M4 8h3.500L9 5.500h6L16.500 8H20v11H4zM15 13a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"),
    Clip("M19 11l-7.500 7.500a4 4 0 0 1-6-6L13 5a2.700 2.700 0 0 1 4 4l-7.500 7.500a1.300 1.300 0 0 1-2-2L14 8"),
    Pc("M4 5h16v11H4zM9 20h6M12 16v4"),
    Clock("M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM12 7.500V12l3 2"),
    User("M15.500 8.500a3.500 3.500 0 1 1-7 0 3.500 3.500 0 0 1 7 0zM5 20c0-4 3-6 7-6s7 2 7 6"),
    Move("M5 12h13M13 7l5 5-5 5"),
    Bug("M8 10a4 4 0 0 1 8 0v5a4 4 0 0 1-8 0zM4 13h4M16 13h4M5 7l3 2.500M19 7l-3 2.500M5 19l3-2.500M19 19l-3-2.500"),
    Story("M7 4h10v16l-5-4-5 4z"),
    Task("M5 5h14v14H5zM8.500 12l2.500 2.500 4.500-5"),
    File("M7 4h7l4 4v12H7zM14 4v4h4"),
    Folder("M4 7a2 2 0 0 1 2-2h3.500l2 2H18a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z"),
    Branch("M7 9v10M7 9a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM17 9a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM17 9c0 4-10 2-10 7"),
    Bolt("M13 4 6 13h5l-1 7 7-9h-5z"),
    Sun("M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM12 3v2M12 19v2M3 12h2M19 12h2M5.600 5.600 7 7M17 17l1.400 1.400M18.400 5.600 17 7M7 17l-1.400 1.400"),
    Comment("M5 5h14v11h-8l-4 4v-4H5z"),
    Calendar("M5 6h14v14H5zM5 10h14M9 3.500V7M15 3.500V7"),
    Dots("M5.500 12h.01M12 12h.01M18.500 12h.01"),
    Video("M4 7h11v10H4zM15 11l5-3v8l-5-3"),
    Cup("M6 8h10v6a4 4 0 0 1-4 4h-2a4 4 0 0 1-4-4zM16 10h2a2 2 0 0 1 0 4h-2"),
    Out("M10 5H5v14h5M10 12h10M16 8l4 4-4 4"),
    Smile("M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM9 10h.01M15 10h.01M8.500 14c2 2.500 5 2.500 7 0"),
    Building("M6 20V4h12v16zM10 8h.01M14 8h.01M10 12h.01M14 12h.01M10 20v-4h4v4"),
    Home("M4 12l8-7 8 7M6.500 10v9h11v-9"),
    Eye("M3 12c2.500-4.500 5.500-6.500 9-6.500s6.500 2 9 6.500c-2.500 4.500-5.500 6.500-9 6.500s-6.500-2-9-6.500zM14.500 12a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z"),
    Filter("M4 5.500h16l-6.200 7.200v4.800L10.200 19v-6.300z"),
    Terminal("M4 5h16v14H4zM7.500 9.500l2.500 2.500-2.500 2.500M12.500 15h4"),
    Hide("M3 12c2.500-4.500 5.500-6.500 9-6.500s6.500 2 9 6.500c-2.500 4.500-5.500 6.500-9 6.500s-6.500-2-9-6.500zM5.500 18.500l13-13"),
    Photo("M4 5h16v14H4zM4 16l5-5 4 4 2.500-2.500L20 17M15.500 9h.01"),
    Info("M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM12 11.500V16M12 8.200h.01"),
    Warn("M12 4.500 3.500 19h17zM12 10v4.200M12 16.600h.01"),
    Flag("M6 20.500V4.500h11.500L15 8.500l2.500 4H6"),
    List("M9.500 6.500H20M9.500 12H20M9.500 17.500H20M4.500 6.500h.01M4.500 12h.01M4.500 17.500h.01"),
    Aim("M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0zM15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"),
    Code("M8.500 7 3.500 12l5 5M15.500 7l5 5-5 5"),
    Split("M4 5.500h6.500v13H4zM13.500 5.500H20v13h-6.500z"),
    Link("M10 14a4 4 0 0 0 5.700 0l3-3a4 4 0 0 0-5.700-5.700l-1 1M14 10a4 4 0 0 0-5.700 0l-3 3a4 4 0 0 0 5.700 5.700l1-1");

    private val made = HashMap<Int, ImageVector>()
    fun at(size: Float, filled: Boolean): ImageVector = made.getOrPut((size * 10).toInt() * 2 + if (filled) 1 else 0) {
        val wide = if (this == More || this == Dots) 3.8f else 1.7f * maxOf(1f, 20f / size)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(path), fill = if (filled) SolidColor(Color.Black) else null, stroke = SolidColor(Color.Black), strokeLineWidth = wide, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round).build()
    }
}
