package ru.nto.guestmanagement.mobile.ui.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RejectedNoticeSheet(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    retryEnabled: Boolean,
    supportingContent: @Composable () -> Unit,
) {
    val headerHeight = 32.dp
    val titleHeight = 36.dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetMaxWidth = 372.dp,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFFD4EC9D),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Box(Modifier.fillMaxWidth().height(542.dp).navigationBarsPadding()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = headerHeight, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(211f))
                Text(
                    text = "Заявка отклонена",
                    modifier = Modifier
                        .widthIn(max = 257.dp)
                        .fillMaxWidth()
                        .heightIn(min = titleHeight),
                    fontSize = 28.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .weight(141f)
                        .widthIn(max = 312.dp)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    supportingContent()
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.widthIn(max = 312.dp).fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF424A31),
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text("Продолжить", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
                }
                Spacer(Modifier.height(9.dp))
                TextButton(
                    onClick = onRetry,
                    enabled = retryEnabled,
                    modifier = Modifier.widthIn(max = 312.dp).fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF5A6147)),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text("Повторить", fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal)
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
            ) {
                DetailsSheetArrow("Закрыть")
            }
        }
    }
}

@Composable
internal fun DetailsSheetArrow(description: String) {
    Canvas(Modifier.size(width = 32.dp, height = 12.dp).semantics {
        contentDescription = description
    }) {
        val color = Color(0xFF5A6147)
        val tip = Offset(size.width / 2f, size.height - 2.dp.toPx())
        val stroke = 2.dp.toPx()
        drawLine(color, Offset(2.dp.toPx(), 2.dp.toPx()), tip, stroke, StrokeCap.Round)
        drawLine(color, tip, Offset(size.width - 2.dp.toPx(), 2.dp.toPx()), stroke, StrokeCap.Round)
    }
}
