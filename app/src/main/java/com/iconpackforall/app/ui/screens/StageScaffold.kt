package com.iconpackforall.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

/**
 * The layout both editors share: the result stays on a stage while the controls live in a deck, so you
 * always see what a change does. On wide windows the stage moves beside the deck.
 */
@Composable
fun StageScaffold(
    deckKey: Any,
    stage: @Composable (Modifier) -> Unit,
    tabs: @Composable () -> Unit,
    action: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    controls: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth > 680.dp || maxHeight < 480.dp
        val stageHeight = (maxHeight * 0.43f).coerceIn(190.dp, 400.dp)

        val deck: @Composable (Modifier) -> Unit = { deckModifier ->
            Surface(
                modifier = deckModifier,
                shape = if (wide) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column {
                    tabs()
                    key(deckKey) {
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = controls
                        )
                    }
                    action()
                }
            }
        }

        if (wide) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                stage(Modifier.weight(1f).fillMaxHeight())
                deck(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                stage(Modifier.fillMaxWidth().height(stageHeight).padding(horizontal = 12.dp))
                deck(Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}
