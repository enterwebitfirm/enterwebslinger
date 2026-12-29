package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

import `in`.enterweb.slinger.core.sessions.model.ToolTarget

@Composable
fun EntityChip(
    entity: NetworkEntity,
    onClick: ((NetworkEntity) -> Unit)? = null,
    onChain: ((NetworkEntity, ToolTarget) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (onChain != null && onClick == null) {
        EntityActionChip(entity = entity, onChain = onChain, modifier = modifier)
        return
    }

    val colors = LocalSlingerGlassColors.current
    val icon = when (entity) {
        is NetworkEntity.Ipv4, is NetworkEntity.Ipv6, is NetworkEntity.Cidr -> Icons.Default.Router
        is NetworkEntity.MacAddress -> Icons.Default.Lan
        is NetworkEntity.Domain, is NetworkEntity.Asn -> Icons.Default.Link
        else -> Icons.Default.QrCode
    }

    Surface(
        modifier = if (onClick != null) modifier.clickable { onClick(entity) } else modifier,
        shape = RoundedCornerShape(6.dp),
        color = colors.surfaceGlassElevated,
        border = BorderStroke(1.dp, colors.borderHairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentCyan,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text(
                text = entity.rawValue,
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
