package com.lcpatch

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LazyListState.aboutProgress(): Float {
    if (firstVisibleItemIndex > 0) return 1f
    val height = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return 0f
    return (firstVisibleItemScrollOffset.toFloat() / height.coerceAtLeast(1)).coerceIn(0f, 1f)
}

// Echo the launcher artwork without running a shader or an idle animation.
internal fun aboutBackground(state: LazyListState) = Modifier.drawWithCache {
    val radius = minOf(size.width * .86f, 360.dp.toPx()).coerceAtLeast(1f)
    val gold = Brush.radialGradient(listOf(Color(0x44FFB944), Color.Transparent),
        Offset(size.width * .17f, 104.dp.toPx()), radius)
    val rose = Brush.radialGradient(listOf(Color(0x32F88391), Color.Transparent),
        Offset(size.width * .96f, 224.dp.toPx()), radius * .86f)
    onDrawBehind {
        val opacity = 1f - state.aboutProgress()
        drawRect(gold, alpha = opacity)
        drawRect(rose, alpha = opacity)
    }
}

internal fun LazyListScope.aboutContent(state: LazyListState, gameVersion: String, rootMode: Boolean, source: () -> Unit) {
    item(key = "identity") {
        Column(Modifier.fillMaxWidth().padding(top = 42.dp, bottom = 62.dp)
            .graphicsLayer { alpha = 1f - ((state.aboutProgress() - .38f) / .4f).coerceIn(0f, 1f) },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(88.dp).squircleSurface(Color.White, cornerRadius = 24.dp)) {
                Image(painterResource(R.drawable.ic_launcher), null, Modifier.fillMaxSize())
            }
            Text("LCPatch", Modifier.padding(top = 12.dp, bottom = 5.dp).semantics { heading() },
                fontSize = 35.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
            Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, textAlign = TextAlign.Center)
        }
    }
    item(key = "project") {
        GlassCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
            SystemArrowPreference("查看原始碼", value = "GitHub", onClick = source)
            SystemSecondaryEntry("開放原始碼與致謝") {
                Text("LCPatch 用於管理 Limbus Company 的漢化包、字型和語言覆蓋。漢化內容與授權條款歸各翻譯組及原作者所有。")
                AboutValue("介面", "compose-miuix-ui · 0.9.5-rc07")
                AboutValue("模組整合", "libxposed API 102")
                AboutValue("繁簡轉換", "opencc4j 1.14.0")
            }
        }
    }
    item(key = "environment") {
        GlassCard(Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
            SystemSecondaryEntry("遊戲與運作環境", last = false) {
                AboutValue("遊戲版本", gameVersion)
                AboutValue("運作模式", if (rootMode) "Root ＋ LSPosed" else "無 root · Stellar")
                AboutValue("儲存目錄", if (rootMode) "/sdcard/LCPatch" else "App 私有儲存空間")
                AboutValue("目標架構", "arm64-v8a")
                AboutValue("介面風格", LocalSystemUiStyle.current.label)
            }
            SystemSecondaryEntry("裝置資訊") {
                AboutValue("機型", "${Build.MANUFACTURER} ${Build.MODEL}")
                AboutValue("裝置", Build.DEVICE)
                AboutValue("系統版本", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                AboutValue("架構", Build.SUPPORTED_ABIS.joinToString())
            }
        }
    }
}

@Composable private fun AboutValue(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp)
        Text(value, fontSize = 16.sp, lineHeight = 23.sp)
    }
}
