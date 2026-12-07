package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DarkSlateCard
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SubtleBorderNavy
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SearchReplaceBar(
  searchQuery: String,
  replaceQuery: String,
  ignoreCase: Boolean,
  matchCount: Int,
  activeMatchIndex: Int,
  onSearchQueryChange: (String) -> Unit,
  onReplaceQueryChange: (String) -> Unit,
  onToggleCaseSensitivity: () -> Unit,
  onPreviousMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onReplaceOne: () -> Unit,
  onReplaceAll: () -> Unit,
  onClose: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = NavySurface,
    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchQueryChange,
          placeholder = { Text("Cari teks subtitle...", color = TextMuted) },
          singleLine = true,
          colors = compactFieldColors(),
          modifier = Modifier.weight(1f).testTag("search_input"),
        )

        Text(
          text =
            if (searchQuery.isBlank()) "0"
            else if (matchCount == 0) "0/0"
            else "${activeMatchIndex + 1}/$matchCount",
          style = MaterialTheme.typography.labelSmall,
          color = if (matchCount > 0) ElectricCyan else TextMuted,
        )

        IconButton(
          onClick = onPreviousMatch,
          enabled = matchCount > 0,
          modifier = Modifier.size(36.dp).testTag("search_prev_button"),
        ) {
          Icon(
            Icons.Rounded.KeyboardArrowUp,
            contentDescription = "Hasil sebelumnya",
            tint = if (matchCount > 0) TextPrimary else TextMuted,
          )
        }

        IconButton(
          onClick = onNextMatch,
          enabled = matchCount > 0,
          modifier = Modifier.size(36.dp).testTag("search_next_button"),
        ) {
          Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = "Hasil berikutnya",
            tint = if (matchCount > 0) TextPrimary else TextMuted,
          )
        }

        IconButton(
          onClick = onClose,
          modifier = Modifier.size(36.dp).testTag("search_close_button"),
        ) {
          Icon(Icons.Rounded.Close, contentDescription = "Tutup pencarian", tint = TextSecondary)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = replaceQuery,
          onValueChange = onReplaceQueryChange,
          placeholder = { Text("Ganti dengan...", color = TextMuted) },
          singleLine = true,
          colors = compactFieldColors(),
          modifier = Modifier.weight(1f).testTag("replace_input"),
        )

        OutlinedButton(
          onClick = onToggleCaseSensitivity,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, if (!ignoreCase) ElectricCyan else SubtleBorderNavy),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = if (!ignoreCase) CyanContainer else DarkSlateCard,
              contentColor = if (!ignoreCase) ElectricCyan else TextSecondary,
            ),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier.height(40.dp).testTag("search_case_toggle"),
        ) {
          Text("Aa", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
          onClick = onReplaceOne,
          enabled = searchQuery.isNotEmpty() && matchCount > 0,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = DarkSlateCard,
              contentColor = TextPrimary,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.height(40.dp).testTag("replace_one_button"),
        ) {
          Text("Ganti", style = MaterialTheme.typography.labelSmall)
        }

        OutlinedButton(
          onClick = onReplaceAll,
          enabled = searchQuery.isNotEmpty() && matchCount > 0,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = CyanContainer.copy(alpha = 0.5f),
              contentColor = ElectricCyan,
            ),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.height(40.dp).testTag("replace_all_button"),
        ) {
          Text("Semua", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun compactFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ElectricCyan,
    unfocusedBorderColor = SubtleBorderNavy,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = DeepNavyBg.copy(alpha = 0.6f),
    unfocusedContainerColor = DarkSlateCard.copy(alpha = 0.6f),
  )
