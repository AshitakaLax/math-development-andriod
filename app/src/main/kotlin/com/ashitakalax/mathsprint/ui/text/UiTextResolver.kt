package com.ashitakalax.mathsprint.ui.text

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalResources
import com.ashitakalax.mathsprint.domain.text.UiArg
import com.ashitakalax.mathsprint.domain.text.UiText

/** The text in the current language, with nested texts resolved first. */
fun Resources.resolve(text: UiText): String {
    val args = text.args.map { arg ->
        when (arg) {
            is UiArg.Literal -> arg.value
            is UiArg.Nested -> resolve(arg.text)
        }
    }
    val res = text.key.stringRes()
    return if (args.isEmpty()) getString(res) else getString(res, *args.toTypedArray())
}

@Composable
@ReadOnlyComposable
fun UiText.asString(): String = LocalResources.current.resolve(this)
