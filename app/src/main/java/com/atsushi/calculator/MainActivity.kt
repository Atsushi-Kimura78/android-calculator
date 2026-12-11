package com.atsushi.calculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atsushi.calculator.ui.theme.CalculatorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CalculatorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    CalculatorScreen()
                }
            }
        }
    }
}

private enum class KeyKind { DIGIT, OPERATOR, FUNCTION, EQUALS }

private data class CalcKey(
    val label: String,
    val action: CalcAction,
    val kind: KeyKind = KeyKind.DIGIT,
)

private val keyRows: List<List<CalcKey>> = listOf(
    listOf(
        CalcKey("(", CalcAction.OpenParen, KeyKind.FUNCTION),
        CalcKey(")", CalcAction.CloseParen, KeyKind.FUNCTION),
        CalcKey("%", CalcAction.Percent, KeyKind.FUNCTION),
        CalcKey("÷", CalcAction.Op('/'), KeyKind.OPERATOR),
    ),
    listOf(
        CalcKey("7", CalcAction.Digit('7')),
        CalcKey("8", CalcAction.Digit('8')),
        CalcKey("9", CalcAction.Digit('9')),
        CalcKey("×", CalcAction.Op('*'), KeyKind.OPERATOR),
    ),
    listOf(
        CalcKey("4", CalcAction.Digit('4')),
        CalcKey("5", CalcAction.Digit('5')),
        CalcKey("6", CalcAction.Digit('6')),
        CalcKey("−", CalcAction.Op('-'), KeyKind.OPERATOR),
    ),
    listOf(
        CalcKey("1", CalcAction.Digit('1')),
        CalcKey("2", CalcAction.Digit('2')),
        CalcKey("3", CalcAction.Digit('3')),
        CalcKey("+", CalcAction.Op('+'), KeyKind.OPERATOR),
    ),
    listOf(
        CalcKey("±", CalcAction.Negate, KeyKind.FUNCTION),
        CalcKey("0", CalcAction.Digit('0')),
        CalcKey(".", CalcAction.Dot),
        CalcKey("=", CalcAction.Equals, KeyKind.EQUALS),
    ),
    listOf(
        CalcKey("AC", CalcAction.Clear, KeyKind.FUNCTION),
        CalcKey("⌫", CalcAction.Backspace, KeyKind.FUNCTION),
    ),
)

/** Keeps the in-progress expression across rotation and process death. */
private val CalculatorStateSaver = listSaver<CalculatorState, Any>(
    save = { listOf(it.expression, it.justEvaluated, it.error) },
    restore = {
        CalculatorState(
            expression = it[0] as String,
            justEvaluated = it[1] as Boolean,
            error = it[2] as Boolean,
        )
    },
)

@Composable
fun CalculatorScreen(modifier: Modifier = Modifier) {
    var state by rememberSaveable(stateSaver = CalculatorStateSaver) {
        mutableStateOf(CalculatorState())
    }
    val preview = CalculatorEngine.preview(state)

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = if (state.error) "Error" else displayExpression(state.expression),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = preview?.let { "= $it" } ?: " ",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }

        keyRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { key ->
                    CalcButton(
                        key = key,
                        modifier = Modifier.weight(1f),
                        onClick = { state = CalculatorEngine.reduce(state, key.action) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CalcButton(
    key: CalcKey,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = when (key.kind) {
        KeyKind.DIGIT -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        KeyKind.OPERATOR -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        KeyKind.FUNCTION -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        KeyKind.EQUALS -> ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = colors,
        shape = MaterialTheme.shapes.large,
    ) {
        Text(text = key.label, fontSize = 22.sp)
    }
}

/** Maps internal ASCII operators to display glyphs. */
private fun displayExpression(expression: String): String =
    expression
        .replace('*', '×')
        .replace('/', '÷')
        .replace('-', '−')
        .ifEmpty { "0" }

@Preview(showBackground = true)
@Composable
private fun CalculatorScreenPreview() {
    CalculatorTheme {
        CalculatorScreen()
    }
}
