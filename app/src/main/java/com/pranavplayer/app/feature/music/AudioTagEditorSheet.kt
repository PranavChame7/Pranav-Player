package com.pranavplayer.app.feature.music

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.pranavplayer.app.R
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.ui.components.AlbumArtwork
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace

/**
 * Offline Audio Tag & Cover Editor Bottom Sheet (Phase 5, Item 6).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTagEditorSheet(
    track: MusicTrack,
    onSave: (
        title: String,
        artist: String,
        album: String,
        year: Int?,
        trackNumber: Int?,
        genre: String?,
        newCoverUri: Uri?,
    ) -> Unit,
    onResetTags: () -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(track.mediaKey) { mutableStateOf(track.title) }
    var artist by remember(track.mediaKey) { mutableStateOf(track.artist) }
    var album by remember(track.mediaKey) { mutableStateOf(track.album) }
    var yearText by remember(track.mediaKey) { mutableStateOf(track.year?.toString().orEmpty()) }
    var trackNumText by remember(track.mediaKey) { mutableStateOf(if (track.trackNumber > 0) track.trackNumber.toString() else "") }
    var genre by remember(track.mediaKey) { mutableStateOf(track.genre.orEmpty()) }
    var pickedCoverUri by remember(track.mediaKey) { mutableStateOf<Uri?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pickedCoverUri = uri
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = PranavShapes.Sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.feature_tag_editor), style = MaterialTheme.typography.titleLarge)

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AlbumArtwork(
                    uri = pickedCoverUri ?: track.albumArtUri,
                    title = title,
                    customImagePath = if (pickedCoverUri == null) track.customThumbnailPath else null,
                    modifier = Modifier.size(72.dp).clip(PranavShapes.Thumbnail),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { coverPicker.launch("image/*") }, shape = PranavShapes.Card) {
                        Icon(Icons.Rounded.Image, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick New Cover")
                    }
                    TextButton(onClick = onResetTags) { Text("Reset Tag Overrides") }
                }
            }

            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("Album") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) yearText = it },
                    label = { Text("Year") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = trackNumText,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) trackNumText = it },
                    label = { Text("Track #") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Genre") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(
                            title.trim().ifBlank { track.title },
                            artist.trim().ifBlank { track.artist },
                            album.trim().ifBlank { track.album },
                            yearText.toIntOrNull(),
                            trackNumText.toIntOrNull(),
                            genre.trim().takeIf { it.isNotBlank() },
                            pickedCoverUri,
                        )
                    },
                    shape = PranavShapes.Card,
                    modifier = Modifier.heightIn(min = PranavSpace.MinTouchTarget),
                ) {
                    Text("Save Tags")
                }
            }
        }
    }
}
