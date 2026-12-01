package br.com.contador_presencial.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.com.contador_presencial.ContadorPresencialApplication
import br.com.contador_presencial.R
import br.com.contador_presencial.ui.theme.Contador_presencialTheme

@Composable
fun ContadorScreen(
    onNavigateToConfiguration: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as ContadorPresencialApplication
    val viewModel: ContadorViewModel =
        viewModel(
            factory =
                ContadorViewModel.provideFactory(
                    historicoVisitasRepository = application.appContainer.historicoVisitasRepository,
                ),
        )
    val visitCount by viewModel.visitCount.collectAsStateWithLifecycle()

    ContadorContent(
        visitCount = visitCount,
        onNavigateToConfiguration = onNavigateToConfiguration,
        modifier = modifier,
    )
}

@Composable
fun ContadorContent(
    visitCount: Int,
    onNavigateToConfiguration: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.presencial_realizado),
                style = MaterialTheme.typography.titleMedium,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = visitCount.toString(),
                style = MaterialTheme.typography.displayLarge,
            )

            Spacer(modifier = Modifier.height(32.dp))

            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onNavigateToConfiguration,
                ) {
                    Text(text = stringResource(R.string.configurations))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun ContadorScreenPreview() {
    Contador_presencialTheme {
        ContadorContent(
            visitCount = 0,
            onNavigateToConfiguration = {},
        )
    }
}