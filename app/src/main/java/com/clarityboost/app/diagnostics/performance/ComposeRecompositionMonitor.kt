package com.clarityboost.app.diagnostics.performance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.clarityboost.app.diagnostics.core.AppDiagnosticsLogger

class RecompositionCounter {
    var count = 0
}

@Composable
fun LogRecompositions(composableName: String) {
    val counter = remember { RecompositionCounter() }
    SideEffect {
        counter.count++
        if (counter.count > 10) {
            AppDiagnosticsLogger.w("ComposeRecomposition", "Recomposition loop or high recomposition detected for $composableName: ${counter.count} times")
        }
    }
}
