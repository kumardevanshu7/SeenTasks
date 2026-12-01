package com.arigatolabs.seen1hr.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arigatolabs.seen1hr.BuildConfig
import com.arigatolabs.seen1hr.R

@Composable
fun ArigatoFooterCard(
    siteUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val safeUrl = siteUrl.trim().ifBlank { DEFAULT_MAIN_SITE_URL }
    val displayHost = safeUrl.removePrefix("https://").removePrefix("http://").trimEnd('/')

    Surface(
        color = SeenColors.SurfaceSoft,
        border = BorderStroke(0.8.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Image(
                painter = painterResource(id = R.drawable.arigato_logo),
                contentDescription = "Arigato Labs",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Arigato Labs · Kumar Devanshu",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SeenColors.Ink,
                )
                Text(
                    text = "$displayHost · v${BuildConfig.VERSION_NAME}",
                    fontSize = 11.sp,
                    color = SeenColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open SeenTasks web app",
                tint = SeenColors.PrimaryActive,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

const val DEFAULT_MAIN_SITE_URL = "https://seen-tasks.vercel.app"
