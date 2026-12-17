package com.lcpatch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest

@PreviewTest @Preview(name="ContainerReadyLight", widthDp=375, heightDp=720)
@Composable fun ContainerReadyLight() = SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
    SystemCanvas {
        Column(Modifier.padding(12.dp)) {
            ContainerEnvironmentStatusCard(ContainerStatus(true, true, true, false, true), false) {}
        }
    }
}

@PreviewTest @Preview(name="ContainerSyncDarkLargeText", widthDp=375, heightDp=900, fontScale=1.5f)
@Composable fun ContainerSyncDarkLargeText() = SystemUiTheme(SystemUiStyle.HyperOS4, "dark") {
    SystemCanvas {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            ContainerEnvironmentStatusCard(ContainerStatus(true, true, true, true, false), true) {}
        }
    }
}

@PreviewTest @Preview(name="ContainerErrorLandscape", widthDp=720, heightDp=375)
@Composable fun ContainerErrorLandscape() = SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
    SystemCanvas {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            ContainerEnvironmentStatusCard(ContainerStatus(false, true, false, true, false, "容器引擎尚未就緒，請重新啟動 LCPatch"), false) {}
        }
    }
}
