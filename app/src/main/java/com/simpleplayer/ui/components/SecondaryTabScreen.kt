package com.simpleplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.simpleplayer.R
import com.simpleplayer.ui.theme.ScreenSizes

@Composable
fun SecondaryTabScreen(title: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(ScreenSizes.gap),
        verticalArrangement = Arrangement.spacedBy(ScreenSizes.gap)
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
        Text(text = stringResource(R.string.demo_section))
    }
}
