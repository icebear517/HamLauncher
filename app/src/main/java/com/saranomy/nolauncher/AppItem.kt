package com.saranomy.nolauncher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class AppItem(
    val name: String,
    val packageName: String
) : Comparable<AppItem> {
    override fun compareTo(other: AppItem): Int {
        return name.compareTo(other.name, true)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    fun Display(
        onClick: () -> Unit,
        onLongClick: () -> Unit,
        modifier: Modifier = Modifier,
        showVisibilityCheck: Boolean = false,
        isVisible: Boolean = true,
        onVisibilityChange: (Boolean) -> Unit = {},
        showTapPageCheck: Boolean = false,
        useTapPageTurn: Boolean = false,
        onTapPageChange: (Boolean) -> Unit = {},
        showSortNumber: Boolean = false,
        sortNumber: Int? = null
    ) {
        Box(modifier = modifier) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                    .padding(1.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    val iconSize = minOf(116.dp, maxWidth * 0.78f, maxHeight * 0.62f)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        NoLauncher.icons[packageName]?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                modifier = Modifier.size(iconSize)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = name,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
                        )
                    }
                }
            }
            if (showSortNumber && sortNumber != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(40.dp),
                    color = Color.Black,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sortNumber.toString(),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            if (showVisibilityCheck) {
                Checkbox(
                    checked = isVisible,
                    onCheckedChange = onVisibilityChange,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                    .size(44.dp)
                )
            }
            if (showTapPageCheck) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .size(48.dp)
                        .clickable {
                            onTapPageChange(!useTapPageTurn)
                        },
                    color = if (useTapPageTurn) Color.Black else Color.White,
                    border = BorderStroke(2.dp, Color.Black),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "↔",
                            color = if (useTapPageTurn) Color.White else Color.Black,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
