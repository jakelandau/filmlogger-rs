package ca.jakelandau.filmlogger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import uniffi.filmlogger_rs_ffi.Format
import uniffi.filmlogger_rs_ffi.ScreenClass

enum class FormatFlag(val label: String, val icon: ImageVector) {
    THREE_D("3D", AppIcons.ThreeD),
    HFR("HFR", AppIcons.Hfr),
    MOTION("Motion", AppIcons.Motion),
}

/** Presentation flags for a theatre or home viewing. */
fun formatFlags(format: Format?): List<FormatFlag> = when (format) {
    null -> emptyList()
    is Format.Home -> buildList {
        if (format.threeD) add(FormatFlag.THREE_D)
        if (format.hfr) add(FormatFlag.HFR)
    }
    is Format.Theatre -> {
        val motionScreen =
            format.screen is ScreenClass.FourDx || format.screen is ScreenClass.Ultra4Dx
        buildList {
            if (format.threeD || motionScreen) add(FormatFlag.THREE_D)
            if (format.hfr) add(FormatFlag.HFR)
            if (format.dbox || motionScreen) add(FormatFlag.MOTION)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormatFlagsRow(format: Format?) {
    val flags = formatFlags(format)
    if (flags.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (flag in flags) FormatFlagChip(flag)
    }
}

@Composable
private fun FormatFlagChip(flag: FormatFlag) {
    Row(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = flag.icon,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(3.dp))
        Text(
            flag.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
