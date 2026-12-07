/*
 * Copyright (c) 2014-2026 Stream.io Inc. All rights reserved.
 *
 * Licensed under the Stream License;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    https://github.com/GetStream/stream-chat-android/blob/main/LICENSE
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.getstream.chat.android.compose.ui.messages.attachments.poll

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.getstream.chat.android.compose.R
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.compose.ui.theme.StreamTokens
import io.getstream.chat.android.models.CreatePollParams

/**
 * Screen for creating a new poll with options and configuration switches.
 *
 * @param onBack Called when the user navigates back from the poll creation screen
 *  (via back press or discard). Resets the ViewModel state.
 * @param onCreatePoll Called when the user submits a new poll configuration.
 * @param onCreatePollLabel Semantic / accessibility label for the poll creation button that triggers [onCreatePoll].
 * @param modifier The modifier to be applied to the root layout of the screen.
 */
@Suppress("LongMethod")
@Composable
public fun CreatePollScreen(
    onBack: () -> Unit,
    onCreatePoll: (CreatePollParams) -> Unit,
    onCreatePollLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val viewModel: CreatePollViewModel = viewModel(
        factory = CreatePollViewModelFactory(ChatTheme.config.polls),
    )
    val backAction = {
        // Invoke reset() - important to clear the ViewModel state. (the view model can be persisted across opening and
        // closing the attachment picker, because it is not a modal one).
        viewModel.reset()
        onBack()
    }
    val state by viewModel.state.collectAsState()
    var isShowingDiscardDialog by remember { mutableStateOf(false) }
    val backOrDiscardDialog = {
        if (state.hasChanges) {
            isShowingDiscardDialog = true
        } else {
            backAction()
        }
    }
    val paneTitleText = stringResource(R.string.stream_compose_poll_title)
    Scaffold(
        contentColor = ChatTheme.colors.textPrimary,
        modifier = modifier
            .systemBarsPadding()
            .imePadding()
            .semantics { paneTitle = paneTitleText },
        containerColor = ChatTheme.colors.backgroundCoreApp,
        topBar = {
            PollCreationHeader(
                modifier = Modifier.fillMaxWidth(),
                enabledCreation = state.isCreationEnabled,
                onPollCreateClickedLabel = onCreatePollLabel,
                onPollCreateClicked = {
                    onCreatePoll(
                        createPollParamsFrom(
                            pollQuestion = state.question,
                            pollOptions = state.optionItemList,
                            state = state,
                        ),
                    )
                    backAction()
                },
                onBackPressed = backOrDiscardDialog,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(StreamTokens.spacingMd)
                .fillMaxSize(),
        ) {
            // Poll question input
            PollQuestionInput(
                question = state.question,
                onQuestionChanged = viewModel::updateQuestion,
            )

            // Options list
            PollOptionList(
                optionItems = state.optionItemList,
                onQuestionsChanged = viewModel::updateOptions,
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Poll configuration switches
            PollSwitchList(
                multipleVotes = state.multipleVotes,
                limitVotesPerPerson = state.limitVotesPerPerson,
                maxVotesPerPersonText = state.maxVotesPerPersonText,
                onMaxVotesChanged = viewModel::updateMaxVotes,
                onMaxVotesFocusLost = viewModel::coerceMaxVotes,
                anonymousPoll = state.anonymousPoll,
                suggestAnOption = state.suggestAnOption,
                allowComments = state.allowComments,
            )

            BackHandler(onBack = backOrDiscardDialog)

            // Discard dialog
            if (isShowingDiscardDialog) {
                PollCreationDiscardDialog(
                    onCancelClicked = { isShowingDiscardDialog = false },
                    onDiscardClicked = {
                        isShowingDiscardDialog = false
                        backAction()
                    },
                )
            }
        }
    }
}

@Preview
@Composable
private fun CreatePollScreenPreview() {
    ChatTheme {
        CreatePollScreen()
    }
}

@Composable
internal fun CreatePollScreen() {
    CreatePollScreen(onBack = {}, onCreatePoll = {})
}
