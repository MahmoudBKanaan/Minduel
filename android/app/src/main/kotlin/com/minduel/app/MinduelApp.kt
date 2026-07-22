package com.minduel.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource

const val MINDUEL_APP_ROOT_TAG = "minduel-app-root"

@Composable
fun MinduelApp() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(MINDUEL_APP_ROOT_TAG),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = stringResource(R.string.app_name))
            }
        }
    }
}
