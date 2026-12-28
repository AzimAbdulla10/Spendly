package com.example.spendly.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spendly.ui.theme.SpendlyTheme

/**
 * The heading of a list that sits on the page rather than in a tile: its name in the body font
 * (Space Grotesk is for figures), and optionally a quiet link to the whole of it. [linkLabel] is
 * what TalkBack reads, since several links on a screen say "See all".
 */
@Composable
fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    link: String? = null,
    linkLabel: String? = null,
    onLink: (() -> Unit)? = null
) {
    val colors = SpendlyTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary
        )
        if (link != null && onLink != null) {
            Text(
                text = link,
                fontSize = 14.sp,
                color = colors.textSecondary,
                modifier = Modifier
                    // The padding widens the tap target; the offset keeps the words on the right edge
                    .offset(x = 10.dp)
                    .clip(CircleShape)
                    .semantics { if (linkLabel != null) contentDescription = linkLabel }
                    .clickable(role = Role.Button, onClick = onLink)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}
