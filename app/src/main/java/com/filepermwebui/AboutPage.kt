package com.lcpatch

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LazyListScope.aboutContent(gameVersion: String, rootMode: Boolean) {
    item { AboutHeader() }
    item {
        val version = gameVersion.substringBefore(" (").ifBlank { "無法讀取" }
        AboutDataCard { stacked ->
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VersionField("LCPatch 版本", BuildConfig.VERSION_NAME)
                    VersionField("遊戲版本", version)
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    VersionField("LCPatch 版本", BuildConfig.VERSION_NAME, Modifier.weight(1f))
                    VersionField("遊戲版本", version, Modifier.weight(1f))
                }
            }
        }
    }
    item {
        AboutDetails(
            "元件與設定",
            "LSPosed 整合" to "libxposed API 102",
            "繁簡轉換" to "opencc4j 1.14.0",
            "介面元件" to "compose-miuix-ui",
            "介面風格" to LocalSystemUiStyle.current.label,
            "目標架構" to "arm64-v8a",
            "儲存位置" to if (rootMode) "/sdcard/LCPatch" else "應用程式專用空間",
        )
    }
    item {
        AboutDetails(
            "裝置資訊",
            "機型" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "裝置代號" to Build.DEVICE,
            "系統版本" to "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}",
            "支援架構" to Build.SUPPORTED_ABIS.joinToString().ifBlank { "無法讀取" },
        )
    }
    item {
        SystemCard(insideMargin = PaddingValues(CardInset)) {
            AboutHeading("致謝與授權")
            Text(
                "感謝翻譯社群與開源專案的貢獻。漢化內容的著作權歸各翻譯組及原作者所有，請依各自的授權條款使用。",
                fontSize = 15.sp, lineHeight = 24.sp,
            )
        }
    }
}

@Composable
private fun AboutHeader() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.size(80.dp).clip(RoundedCornerShape(24.dp)),
        )
        Text(
            "LCPatch", modifier = Modifier.padding(top = 12.dp).semantics { heading() },
            fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold,
        )
        Text(
            "管理 Limbus Company 的社群與自訂漢化包，修正字型並設定語言覆蓋。",
            modifier = Modifier.widthIn(max = 360.dp).padding(top = 4.dp),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AboutHeading(title: String) {
    Text(
        title, style = MiuixTheme.textStyles.title2,
        modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
    )
}

@Composable
private fun AboutDataCard(title: String? = null, content: @Composable (stacked: Boolean) -> Unit) {
    SystemCard(insideMargin = PaddingValues(CardInset)) {
        if (title != null) AboutHeading(title)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            content(maxWidth < 272.dp * LocalDensity.current.fontScale)
        }
    }
}

@Composable
private fun VersionField(label: String, version: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(version, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun AboutDetails(title: String, vararg fields: Pair<String, String>) {
    AboutDataCard(title) { stacked ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((label, value) in fields) AboutField(label, value, stacked)
        }
    }
}

@Composable
private fun AboutField(label: String, value: String, stacked: Boolean) {
    val field = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
    val secondary = MiuixTheme.colorScheme.onSurfaceVariantSummary
    if (stacked) {
        Column(field) {
            Text(label, color = secondary, fontSize = 14.sp, lineHeight = 20.sp)
            Text(value, fontSize = 16.sp, lineHeight = 24.sp)
        }
    } else {
        Row(field, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(label, color = secondary, fontSize = 15.sp, lineHeight = 24.sp)
            Text(value, modifier = Modifier.weight(1f), fontSize = 16.sp,
                lineHeight = 24.sp, textAlign = TextAlign.End)
        }
    }
}
