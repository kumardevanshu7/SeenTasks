package com.arigatolabs.seen1hr.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
        color = SeenColors.SurfaceCard,
        border = BorderStroke(1.dp, SeenColors.Hairline),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.arigato_logo),
                    contentDescription = "Arigato Labs",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp)),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Arigato Labs · SeenTasks",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeenColors.Ink,
                    )
                    Text(
                        text = "Built by Kumar Devanshu · v${BuildConfig.VERSION_NAME}",
                        fontSize = 11.sp,
                        color = SeenColors.Muted,
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                    }
                },
                border = BorderStroke(1.dp, SeenColors.Hairline),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Open Main Site · $displayHost",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SeenColors.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open SeenTasks main site",
                        tint = SeenColors.PrimaryActive,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

const val DEFAULT_MAIN_SITE_URL = "https://seen-tasks.vercel.app"
