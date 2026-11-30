package id.bangsadigital.riosense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bangsadigital.riosense.ui.theme.ObsidianColors

private const val MAX_ODOMETER_KM = 999_999

/**
 * Tour setup step "Enter your odometer" (only while the odometer is still unsynced).
 * Optional: "Not now" continues the tour; Home keeps its quiet "Need Sync" label.
 */
@Composable
fun OdometerSetupCard(
    isId: Boolean,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    stepNumber: Int = 0,
    totalSteps: Int = 0
) {
    var digits by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val km = digits.toIntOrNull() ?: 0
    val canSave = km in 1..MAX_ODOMETER_KM
    val save = {
        if (canSave) {
            focusManager.clearFocus()
            onSave(km)
        }
    }
    val cardShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { focusManager.clearFocus() }
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 410.dp)
                .fillMaxWidth()
                .shadow(28.dp, cardShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(cardShape)
                .background(Color(0xF711141C))
                .border(1.dp, ObsidianColors.ObsidianBorder, cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (totalSteps > 0) {
                TourStepCounter(stepNumber = stepNumber, totalSteps = totalSteps)
            }
            Text(
                text = if (isId) "Isi Odometer Sekarang" else "Enter Your Odometer",
                color = ObsidianColors.PureSilver,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isId) {
                    "Lihat angka ODO di panel speedometer, lalu masukkan di sini. Dipakai untuk pengingat servis & penambahan km otomatis via GPS."
                } else {
                    "Check the ODO reading on your instrument cluster and enter it here. Used for service reminders & automatic GPS mileage."
                },
                color = ObsidianColors.MutedSilver,
                fontSize = 11.5.sp,
                lineHeight = 16.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0A0C10))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (digits.isEmpty()) {
                        Text(
                            text = if (isId) "contoh 87.450" else "e.g. 87,450",
                            color = ObsidianColors.DimSilver,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    BasicTextField(
                        value = digits,
                        onValueChange = { input ->
                            digits = input.filter(Char::isDigit).trimStart('0').take(6)
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = ObsidianColors.PureSilver,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(ObsidianColors.PureSilver),
                        visualTransformation = ThousandsSeparatorTransformation(if (isId) '.' else ','),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    text = "KM",
                    color = ObsidianColors.MutedSilver,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            focusManager.clearFocus()
                            onDismiss()
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (isId) "Nanti saja" else "Not now",
                        color = ObsidianColors.DimSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (canSave) ObsidianColors.PureSilver else ObsidianColors.DarkGreyButton)
                        .clickable(enabled = canSave) { save() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isId) "Simpan" else "Save",
                        color = if (canSave) ObsidianColors.DeepObsidian else ObsidianColors.DimSilver,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/** Shows 87450 as 87.450 (ID) / 87,450 (EN) while the underlying value stays digits-only. */
private class ThousandsSeparatorTransformation(private val separator: Char) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.length <= 3) return TransformedText(text, OffsetMapping.Identity)
        val out = StringBuilder()
        raw.forEachIndexed { i, c ->
            if (i > 0 && (raw.length - i) % 3 == 0) out.append(separator)
            out.append(c)
        }
        val formatted = out.toString()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val sepsBefore = (0 until offset).count { i -> i > 0 && (raw.length - i) % 3 == 0 }
                return offset + sepsBefore
            }

            override fun transformedToOriginal(offset: Int): Int =
                formatted.take(offset).count { it != separator }
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}
