package com.envisio.astra.presentation.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.envisio.astra.presentation.state.OverlayState
import com.envisio.astra.domain.model.QuizCaptureMode
import com.envisio.astra.presentation.theme.AccentPurple
import com.envisio.astra.presentation.theme.AstraTheme
import com.envisio.astra.presentation.theme.BorderGray
import com.envisio.astra.presentation.theme.MatteBlack
import com.envisio.astra.presentation.theme.MatteSurface
import com.envisio.astra.presentation.theme.MatteSurfaceVariant
import com.envisio.astra.presentation.theme.TextPrimary
import com.envisio.astra.presentation.theme.TextSecondary

@Composable
fun FloatingResultCard(
    state: OverlayState,
    capturedPageCount: Int,
    captureMode: QuizCaptureMode,
    isCollapsed: Boolean,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onCaptureNew: () -> Unit,
    onAddPage: () -> Unit,
    onAnswerQuiz: () -> Unit,
    onSwitchQuizMode: () -> Unit,
    onToggleCollapsed: () -> Unit,
    onTogglePassThrough: () -> Unit,
    onFollowUp: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var followUpText by remember { mutableStateOf("") }

    AstraTheme {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, BorderGray, RoundedCornerShape(18.dp)),
            color = MatteBlack,
            tonalElevation = 8.dp,
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(AccentPurple)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Astra AI Assistant",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onToggleCollapsed) {
                            Text(if (isCollapsed) "Expand" else "Collapse", color = TextSecondary, fontSize = 12.sp)
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hide Answer Panel",
                                tint = TextSecondary
                            )
                        }
                    }
                }

                if (isCollapsed) {
                    Text(
                        text = "Answer panel collapsed — use Expand to continue.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                Spacer(modifier = Modifier.height(12.dp))

                // Content Area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 320.dp)
                        .background(MatteSurface, RoundedCornerShape(12.dp))
                        .border(0.5.dp, BorderGray, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    when (state) {
                        is OverlayState.Idle -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Ready to analyze screen",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tap the capture button or floating action icon to scan screen text.",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }

                        is OverlayState.Processing -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(
                                    color = AccentPurple,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Extracting text & querying AI...",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        is OverlayState.Success -> {
                            val scrollState = rememberScrollState()
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                            ) {
                                Text(
                                    text = "Answer",
                                    color = AccentPurple,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                SelectionContainer {
                                    Text(
                                        text = state.answer,
                                        color = TextPrimary,
                                        fontSize = 15.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.Normal
                                    )
                                }

                                if (!state.explanation.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MatteSurfaceVariant, RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Column {
                                            Text(
                                                text = "Explanation",
                                                color = AccentPurple,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            SelectionContainer {
                                                Text(
                                                    text = state.explanation,
                                                    color = TextSecondary,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                if (!state.modelUsed.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Model: ${state.modelUsed}",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }

                                if (state.pageCount > 1) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Built from ${state.pageCount} captured pages",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        is OverlayState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Unable to process",
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = state.message,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = followUpText,
                        onValueChange = { followUpText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Ask about this scan…", color = TextSecondary, fontSize = 13.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = AccentPurple,
                            unfocusedBorderColor = BorderGray,
                            cursorColor = AccentPurple
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val question = followUpText.trim()
                            if (question.isNotBlank()) {
                                followUpText = ""
                                onFollowUp(question)
                            }
                        },
                        enabled = followUpText.isNotBlank(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
                    ) { Text("Ask", fontSize = 12.sp) }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // This count comes from the session, not from the last answer state.
                // It therefore remains visible while Astra is processing or after an error.
                val collectedPages = capturedPageCount
                if (collectedPages > 0) {
                    Button(
                        onClick = onAnswerQuiz,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Send $collectedPages collected page${if (collectedPages == 1) "" else "s"} to Astra", color = TextPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state is OverlayState.Success) {
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Astra AI Answer", state.answer)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Copied answer to clipboard", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Answer",
                                tint = TextSecondary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (collectedPages > 0) {
                            TextButton(onClick = onAddPage) {
                                Text("Add page ($collectedPages)", fontSize = 12.sp, color = TextSecondary)
                            }
                            TextButton(onClick = onAnswerQuiz) {
                                Text("Send pages", fontSize = 12.sp, color = AccentPurple)
                            }
                        }
                        if (state is OverlayState.Success) {
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val fullText = buildString {
                                        append(state.answer)
                                        if (!state.explanation.isNullOrBlank()) append("\n\nExplanation\n${state.explanation}")
                                    }
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Astra AI response", fullText))
                                    Toast.makeText(context, "Copied answer and explanation", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, "Copy answer and explanation", tint = AccentPurple)
                            }
                        }
                        TextButton(onClick = onSwitchQuizMode) {
                            Text(
                                if (captureMode == QuizCaptureMode.AUTOMATIC) "Mode: Automatic" else "Mode: Manual",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                        TextButton(onClick = onTogglePassThrough) {
                            Text("Use app", fontSize = 12.sp, color = TextSecondary)
                        }

                        if (state is OverlayState.Error && state.isRetryable) {
                            OutlinedButton(
                                onClick = onRetry,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry", fontSize = 13.sp)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Button(
                            onClick = onCaptureNew,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple)
                        ) {
                            Text(
                                if (captureMode == QuizCaptureMode.AUTOMATIC) "Collect page" else "Scan screen",
                                fontSize = 13.sp,
                                color = TextPrimary
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
