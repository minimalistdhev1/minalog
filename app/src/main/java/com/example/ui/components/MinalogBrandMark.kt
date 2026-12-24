package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.MinalogGold
import com.example.ui.theme.MinalogGoldMuted
import com.example.ui.theme.MinalogGreen

@Composable
fun MinalogSplashCard(modifier: Modifier = Modifier) {
  Card(
    shape = RoundedCornerShape(32.dp),
    colors = CardDefaults.cardColors(containerColor = MinalogGreen),
    border = BorderStroke(1.dp, MinalogGold),
    modifier = modifier.testTag("minalog_splash_card"),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(R.drawable.ic_minalog_book),
        contentDescription = stringResource(R.string.app_name),
        modifier = Modifier.size(72.dp),
      )
      Text(
        text = "minalog",
        style =
          MaterialTheme.typography.headlineMedium.copy(
            fontFamily = FontFamily.Serif,
            letterSpacing = 1.sp,
          ),
        color = MinalogGold,
      )
      Text(
        text = stringResource(R.string.minalog_tagline),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp),
        color = MinalogGoldMuted,
        textAlign = TextAlign.Center,
      )
    }
  }
}
