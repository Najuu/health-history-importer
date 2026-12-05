package com.example.shimport.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.shimport.R

/** The privacy policy, shown in the app and when Health Connect asks for it. */
@Composable
fun PrivacyPolicy(modifier: Modifier = Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.privacy_intro), style = MaterialTheme.typography.bodyLarge)
        for ((title, body) in listOf(
            R.string.privacy_data_title to R.string.privacy_data_body,
            R.string.privacy_use_title to R.string.privacy_use_body,
            R.string.privacy_storage_title to R.string.privacy_storage_body,
            R.string.privacy_delete_title to R.string.privacy_delete_body,
        )) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
