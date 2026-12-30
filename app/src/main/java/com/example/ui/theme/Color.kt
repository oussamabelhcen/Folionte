package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.data.model.BranchColor
import com.example.data.model.NoteColor
import com.example.data.model.TaskPriority

// Editorial Paper & Ink Light Palette
val PaperBackground = Color(0xFFFAF9F6)
val PaperSurface = Color(0xFFFFFFFF)
val PaperSurfaceVariant = Color(0xFFF1EFEA)
val PaperSurfaceContainer = Color(0xFFF5F3EE)
val PaperSidebar = Color(0xFFF3F1EC)
val InkPrimary = Color(0xFF1A1918)
val InkSecondary = Color(0xFF66625C)
val InkOutline = Color(0xFFE3DFD7)
val InkOutlineVariant = Color(0xFFECE9E2)

val CobaltPrimaryLight = Color(0xFF2D5BFF)
val CobaltContainerLight = Color(0xFFE8EEFF)
val OnCobaltContainerLight = Color(0xFF122C82)

val CoralSecondaryLight = Color(0xFFD95340)
val CoralContainerLight = Color(0xFFFDECE9)
val OnCoralContainerLight = Color(0xFF6E2116)

val SageTertiaryLight = Color(0xFF1F8A65)
val SageContainerLight = Color(0xFFE4F6EE)
val OnSageContainerLight = Color(0xFF0E4733)

// Obsidian Ink Dark Palette
val ObsidianBackground = Color(0xFF121316)
val ObsidianSurface = Color(0xFF1B1D22)
val ObsidianSurfaceVariant = Color(0xFF252830)
val ObsidianSurfaceContainer = Color(0xFF20232A)
val ObsidianSidebar = Color(0xFF16181D)
val ChalkPrimary = Color(0xFFF2F0EC)
val ChalkSecondary = Color(0xFF9C9891)
val ObsidianOutline = Color(0xFF323640)
val ObsidianOutlineVariant = Color(0xFF262A33)

val CobaltPrimaryDark = Color(0xFF7B98FF)
val CobaltContainerDark = Color(0xFF213161)
val OnCobaltContainerDark = Color(0xFFDCE4FF)

val CoralSecondaryDark = Color(0xFFFF8370)
val CoralContainerDark = Color(0xFF4F241E)
val OnCoralContainerDark = Color(0xFFFFDAD4)

val SageTertiaryDark = Color(0xFF4FD1A5)
val SageContainerDark = Color(0xFF183D30)
val OnSageContainerDark = Color(0xFFC8F7E5)

@Immutable
data class PriorityBadgePalette(
    val container: Color,
    val content: Color
)

@Immutable
data class BranchColorPalette(
    val accent: Color,
    val surface: Color,
    val border: Color,
    val onSurface: Color
)

@Immutable
data class FolioExtendedColors(
    val sidebarBackground: Color,
    val subtleDivider: Color,
    val dotGridColor: Color,
    val noteColors: Map<NoteColor, Color>,
    val noteBorders: Map<NoteColor, Color>,
    val branchPalettes: Map<BranchColor, BranchColorPalette>,
    val highPriority: PriorityBadgePalette,
    val mediumPriority: PriorityBadgePalette,
    val lowPriority: PriorityBadgePalette,
    val noteBadgeContainer: Color,
    val noteBadgeContent: Color
) {
    fun noteFill(color: NoteColor): Color = noteColors[color] ?: noteColors.getValue(NoteColor.DEFAULT)
    fun noteBorder(color: NoteColor): Color = noteBorders[color] ?: noteBorders.getValue(NoteColor.DEFAULT)

    fun branchPalette(color: BranchColor): BranchColorPalette =
        branchPalettes[color] ?: branchPalettes.getValue(BranchColor.INDIGO)

    fun priorityPalette(priority: TaskPriority): PriorityBadgePalette = when (priority) {
        TaskPriority.HIGH -> highPriority
        TaskPriority.MEDIUM -> mediumPriority
        TaskPriority.LOW -> lowPriority
    }
}

val LightExtendedColors = FolioExtendedColors(
    sidebarBackground = PaperSidebar,
    subtleDivider = InkOutlineVariant,
    dotGridColor = Color(0xFFD6D2C9),
    noteColors = mapOf(
        NoteColor.DEFAULT to Color(0xFFFFFFFF),
        NoteColor.SUNBEAM to Color(0xFFFFF8DC),
        NoteColor.SAGE to Color(0xFFE9F6EE),
        NoteColor.SKY to Color(0xFFE8F2FD),
        NoteColor.ROSE to Color(0xFFFDECE9),
        NoteColor.LAVENDER to Color(0xFFF0EBFE),
        NoteColor.SAND to Color(0xFFF5EFE6)
    ),
    noteBorders = mapOf(
        NoteColor.DEFAULT to Color(0xFFE5E1D8),
        NoteColor.SUNBEAM to Color(0xFFEDE0A8),
        NoteColor.SAGE to Color(0xFFC6E5D3),
        NoteColor.SKY to Color(0xFFC5DCF8),
        NoteColor.ROSE to Color(0xFFF3CFC8),
        NoteColor.LAVENDER to Color(0xFFD9CCF9),
        NoteColor.SAND to Color(0xFFE3D5C1)
    ),
    branchPalettes = mapOf(
        BranchColor.INDIGO to BranchColorPalette(Color(0xFF2D5BFF), Color(0xFFF3F6FF), Color(0xFFBCCBFF), Color(0xFF172766)),
        BranchColor.CORAL to BranchColorPalette(Color(0xFFE05A47), Color(0xFFFFF3F1), Color(0xFFF7C3BB), Color(0xFF692016)),
        BranchColor.EMERALD to BranchColorPalette(Color(0xFF1F8A65), Color(0xFFEDF9F4), Color(0xFFB3E3D0), Color(0xFF0E4532)),
        BranchColor.AMBER to BranchColorPalette(Color(0xFFD9820B), Color(0xFFFFF8EB), Color(0xFFF5D49B), Color(0xFF6B3F04)),
        BranchColor.VIOLET to BranchColorPalette(Color(0xFF7C4DFF), Color(0xFFF5F1FF), Color(0xFFD2C2FF), Color(0xFF391F7A)),
        BranchColor.TEAL to BranchColorPalette(Color(0xFF0E8A9C), Color(0xFFECF9FB), Color(0xFFADE0E8), Color(0xFF0A4750)),
        BranchColor.ROSE to BranchColorPalette(Color(0xFFD83B78), Color(0xFFFFF0F6), Color(0xFFF5B8D0), Color(0xFF6B1839)),
        BranchColor.SLATE to BranchColorPalette(Color(0xFF525D6E), Color(0xFFF3F5F7), Color(0xFFC9D1DC), Color(0xFF232933))
    ),
    highPriority = PriorityBadgePalette(Color(0xFFFDE9E7), Color(0xFFC03528)),
    mediumPriority = PriorityBadgePalette(Color(0xFFFEF4DC), Color(0xFF9C6608)),
    lowPriority = PriorityBadgePalette(Color(0xFFE4F5EE), Color(0xFF176B4E)),
    noteBadgeContainer = Color(0xFFEEF1FF),
    noteBadgeContent = Color(0xFF284CC9)
)

val DarkExtendedColors = FolioExtendedColors(
    sidebarBackground = ObsidianSidebar,
    subtleDivider = ObsidianOutlineVariant,
    dotGridColor = Color(0xFF2E323D),
    noteColors = mapOf(
        NoteColor.DEFAULT to Color(0xFF1D2026),
        NoteColor.SUNBEAM to Color(0xFF332D1B),
        NoteColor.SAGE to Color(0xFF1B2E25),
        NoteColor.SKY to Color(0xFF1B283A),
        NoteColor.ROSE to Color(0xFF36201E),
        NoteColor.LAVENDER to Color(0xFF27213B),
        NoteColor.SAND to Color(0xFF2E2820)
    ),
    noteBorders = mapOf(
        NoteColor.DEFAULT to Color(0xFF2F3440),
        NoteColor.SUNBEAM to Color(0xFF524727),
        NoteColor.SAGE to Color(0xFF2B4A3B),
        NoteColor.SKY to Color(0xFF2C425E),
        NoteColor.ROSE to Color(0xFF59322E),
        NoteColor.LAVENDER to Color(0xFF423763),
        NoteColor.SAND to Color(0xFF4B4032)
    ),
    branchPalettes = mapOf(
        BranchColor.INDIGO to BranchColorPalette(Color(0xFF7B98FF), Color(0xFF1D243B), Color(0xFF3E5291), Color(0xFFE3EAFF)),
        BranchColor.CORAL to BranchColorPalette(Color(0xFFFF8370), Color(0xFF361F1C), Color(0xFF7D4036), Color(0xFFFFDFDA)),
        BranchColor.EMERALD to BranchColorPalette(Color(0xFF4FD1A5), Color(0xFF162E25), Color(0xFF2F6E57), Color(0xFFD2FAEC)),
        BranchColor.AMBER to BranchColorPalette(Color(0xFFFFBE5C), Color(0xFF332816), Color(0xFF7A5B27), Color(0xFFFFECCB)),
        BranchColor.VIOLET to BranchColorPalette(Color(0xFFB38CFF), Color(0xFF261E3B), Color(0xFF5A448F), Color(0xFFEBE2FF)),
        BranchColor.TEAL to BranchColorPalette(Color(0xFF4FD0E3), Color(0xFF152C31), Color(0xFF2D6A75), Color(0xFFD3F7FC)),
        BranchColor.ROSE to BranchColorPalette(Color(0xFFFF7CB0), Color(0xFF361C29), Color(0xFF7D3858), Color(0xFFFFDCEF)),
        BranchColor.SLATE to BranchColorPalette(Color(0xFF9AA5B8), Color(0xFF22262E), Color(0xFF485060), Color(0xFFE6EAF0))
    ),
    highPriority = PriorityBadgePalette(Color(0xFF47201C), Color(0xFFFF8F82)),
    mediumPriority = PriorityBadgePalette(Color(0xFF423315), Color(0xFFFFCA6B)),
    lowPriority = PriorityBadgePalette(Color(0xFF183B2E), Color(0xFF66DFB6)),
    noteBadgeContainer = Color(0xFF222E54),
    noteBadgeContent = Color(0xFF9CB3FF)
)
