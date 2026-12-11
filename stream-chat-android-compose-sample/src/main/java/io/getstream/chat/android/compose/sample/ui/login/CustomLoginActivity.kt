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

package io.getstream.chat.android.compose.sample.ui.login

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import io.getstream.chat.android.client.BuildConfig
import io.getstream.chat.android.compose.sample.ChatHelper
import io.getstream.chat.android.compose.sample.R
import io.getstream.chat.android.compose.sample.data.UserCredentials
import io.getstream.chat.android.compose.sample.data.customSettings
import io.getstream.chat.android.compose.sample.feature.channel.list.ChannelsActivity
import io.getstream.chat.android.compose.sample.ui.SampleChatTheme
import io.getstream.chat.android.compose.sample.ui.chats.ChatsActivity
import io.getstream.chat.android.compose.ui.theme.ChatTheme
import io.getstream.chat.android.models.User
import io.getstream.result.Error
import kotlinx.coroutines.launch
import io.getstream.chat.android.compose.R as ComposeR

/**
 * An Activity that allows users to manually log in to an environment with an API key,
 * user ID, user token and user name.
 */
class CustomLoginActivity : AppCompatActivity() {

    private val settings by lazy { customSettings() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            SampleChatTheme {
                CustomLoginScreen(
                    onBackButtonClick = ::finish,
                    onLoginButtonClick = { userCredentials ->
                        ChatHelper.initializeSdk(applicationContext, userCredentials.apiKey)

                        lifecycleScope.launch {
                            ChatHelper.connectUser(
                                userCredentials = userCredentials,
                                onSuccess = ::openChannels,
                                onError = ::showError,
                            )
                        }
                    },
                )
            }
        }
    }

    @Composable
    fun CustomLoginScreen(
        onBackButtonClick: () -> Unit,
        onLoginButtonClick: (UserCredentials) -> Unit,
    ) {
        Scaffold(
            containerColor = ChatTheme.colors.backgroundCoreApp,
            topBar = { CustomLoginToolbar(onClick = onBackButtonClick) },
            content = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(it)
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    var apiKeyText by remember { mutableStateOf("") }
                    var userIdText by remember { mutableStateOf("") }
                    var userTokenText by remember { mutableStateOf("") }
                    var userNameText by remember { mutableStateOf("") }
                    var isAdaptiveLayoutEnabled by remember { mutableStateOf(settings.isAdaptiveLayoutEnabled) }
                    var isChannelPinningEnabled by remember {
                        mutableStateOf(settings.isChannelPinningEnabled)
                    }
                    var isComposerLinkPreviewEnabled by remember {
                        mutableStateOf(settings.isComposerLinkPreviewEnabled)
                    }
                    var isComposerFloatingStyleEnabled by remember {
                        mutableStateOf(settings.isComposerFloatingStyleEnabled)
                    }
                    var isSystemAttachmentPickerEnabled by remember {
                        mutableStateOf(settings.isSystemAttachmentPickerEnabled)
                    }
                    var isLocationSharingEnabled by remember {
                        mutableStateOf(settings.isLocationSharingEnabled)
                    }
                    var isLocalUnreadCountEnabled by remember {
                        mutableStateOf(settings.isLocalUnreadCountEnabled)
                    }
                    var isChannelSearchEnabled by remember {
                        mutableStateOf(settings.isChannelSearchEnabled)
                    }
                    var isMemberNameSearchEnabled by remember {
                        mutableStateOf(settings.isMemberNameSearchEnabled)
                    }
                    var isUnifiedSearchEnabled by remember {
                        mutableStateOf(settings.isUnifiedSearchEnabled)
                    }
                    var isMarkdownEnabled by remember {
                        mutableStateOf(settings.isMarkdownEnabled)
                    }
                    var isScheduledMessagesEnabled by remember {
                        mutableStateOf(settings.isScheduledMessagesEnabled)
                    }

                    val isLoginButtonEnabled = apiKeyText.isNotEmpty() &&
                        userIdText.isNotEmpty() &&
                        userTokenText.isNotEmpty()

                    val featureFlags = listOf(
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_adaptive_layout_label),
                            description = stringResource(R.string.custom_login_flag_adaptive_layout_description),
                            value = isAdaptiveLayoutEnabled,
                            onValueChange = {
                                isAdaptiveLayoutEnabled = it
                                settings.isAdaptiveLayoutEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_channel_pinning_label),
                            description = stringResource(R.string.custom_login_flag_channel_pinning_description),
                            value = isChannelPinningEnabled,
                            onValueChange = {
                                isChannelPinningEnabled = it
                                settings.isChannelPinningEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_composer_link_preview_label),
                            description = stringResource(
                                R.string.custom_login_flag_composer_link_preview_description,
                            ),
                            value = isComposerLinkPreviewEnabled,
                            onValueChange = {
                                isComposerLinkPreviewEnabled = it
                                settings.isComposerLinkPreviewEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_composer_floating_style_label),
                            description = stringResource(
                                R.string.custom_login_flag_composer_floating_style_description,
                            ),
                            value = isComposerFloatingStyleEnabled,
                            onValueChange = {
                                isComposerFloatingStyleEnabled = it
                                settings.isComposerFloatingStyleEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_system_attachment_picker_label),
                            description = stringResource(
                                R.string.custom_login_flag_system_attachment_picker_description,
                            ),
                            value = isSystemAttachmentPickerEnabled,
                            onValueChange = {
                                isSystemAttachmentPickerEnabled = it
                                settings.isSystemAttachmentPickerEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_location_sharing_label),
                            description = stringResource(R.string.custom_login_flag_location_sharing_description),
                            value = isLocationSharingEnabled,
                            onValueChange = {
                                isLocationSharingEnabled = it
                                settings.isLocationSharingEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_local_unread_count_label),
                            description = stringResource(R.string.custom_login_flag_local_unread_count_description),
                            value = isLocalUnreadCountEnabled,
                            onValueChange = {
                                isLocalUnreadCountEnabled = it
                                settings.isLocalUnreadCountEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_channel_search_label),
                            description = stringResource(R.string.custom_login_flag_channel_search_description),
                            value = isChannelSearchEnabled,
                            onValueChange = {
                                isChannelSearchEnabled = it
                                settings.isChannelSearchEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_member_name_search_label),
                            description = stringResource(R.string.custom_login_flag_member_name_search_description),
                            value = isMemberNameSearchEnabled,
                            onValueChange = {
                                isMemberNameSearchEnabled = it
                                settings.isMemberNameSearchEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_unified_search_label),
                            description = stringResource(R.string.custom_login_flag_unified_search_description),
                            value = isUnifiedSearchEnabled,
                            onValueChange = {
                                isUnifiedSearchEnabled = it
                                settings.isUnifiedSearchEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_markdown_label),
                            description = stringResource(R.string.custom_login_flag_markdown_description),
                            value = isMarkdownEnabled,
                            onValueChange = {
                                isMarkdownEnabled = it
                                settings.isMarkdownEnabled = it
                            },
                        ),
                        FeatureFlag(
                            label = stringResource(R.string.custom_login_flag_scheduled_messages_label),
                            description = stringResource(R.string.custom_login_flag_scheduled_messages_description),
                            value = isScheduledMessagesEnabled,
                            onValueChange = {
                                isScheduledMessagesEnabled = it
                                settings.isScheduledMessagesEnabled = it
                            },
                        ),
                    )

                    CustomLoginInputField(
                        hint = stringResource(id = R.string.custom_login_hint_api_key),
                        value = apiKeyText,
                        onValueChange = { apiKeyText = it },
                    )

                    CustomLoginInputField(
                        hint = stringResource(id = R.string.custom_login_hint_user_id),
                        value = userIdText,
                        onValueChange = { userIdText = it },
                    )

                    CustomLoginInputField(
                        hint = stringResource(id = R.string.custom_login_hint_user_token),
                        value = userTokenText,
                        onValueChange = { userTokenText = it },
                    )

                    CustomLoginInputField(
                        hint = stringResource(id = R.string.custom_login_hint_user_name),
                        value = userNameText,
                        onValueChange = { userNameText = it },
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                    featureFlags.forEach { flag ->
                        FeatureFlagField(
                            value = flag.value,
                            label = flag.label,
                            description = flag.description,
                            onValueChange = flag.onValueChange,
                        )
                    }

                    CustomLoginButton(
                        enabled = isLoginButtonEnabled,
                        onClick = {
                            onLoginButtonClick(
                                UserCredentials(
                                    apiKey = apiKeyText,
                                    user = User(
                                        id = userIdText,
                                        name = userNameText,
                                    ),
                                    token = userTokenText,
                                ),
                            )
                        },
                    )

                    Text(
                        modifier = Modifier.padding(16.dp),
                        text = stringResource(R.string.sdk_version_template, BuildConfig.STREAM_CHAT_VERSION),
                        fontSize = 14.sp,
                        color = ChatTheme.colors.textSecondary,
                    )
                }
            },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun CustomLoginToolbar(onClick: () -> Unit) {
        TopAppBar(
            title = {
                Text(text = stringResource(id = R.string.user_login_advanced_options))
            },
            navigationIcon = {
                IconButton(
                    onClick = onClick,
                ) {
                    Icon(
                        painter = painterResource(id = ComposeR.drawable.stream_design_ic_arrow_left),
                        contentDescription = null,
                        tint = ChatTheme.colors.textPrimary,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ChatTheme.colors.backgroundCoreElevation1),
        )
    }

    @Composable
    private fun CustomLoginInputField(
        hint: String,
        value: String,
        onValueChange: (String) -> Unit,
    ) {
        TextField(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .height(56.dp),
            value = value,
            onValueChange = { onValueChange(it) },
            singleLine = true,
            label = { Text(hint) },
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedTextColor = ChatTheme.colors.textPrimary,
                unfocusedTextColor = ChatTheme.colors.textPrimary,
                focusedContainerColor = ChatTheme.colors.backgroundCoreSurfaceDefault,
                unfocusedContainerColor = ChatTheme.colors.backgroundCoreSurfaceDefault,
                cursorColor = ChatTheme.colors.accentPrimary,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedLabelColor = ChatTheme.colors.accentPrimary,
                unfocusedLabelColor = ChatTheme.colors.textSecondary,
            ),
        )
    }

    @Composable
    private fun CustomLoginButton(
        enabled: Boolean,
        onClick: () -> Unit = {},
    ) {
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            enabled = enabled,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ChatTheme.colors.accentPrimary,
                disabledContainerColor = ChatTheme.colors.backgroundUtilityDisabled,
            ),
            onClick = onClick,
        ) {
            Text(
                text = stringResource(id = R.string.custom_login_button_text),
                fontSize = 16.sp,
                color = Color.White,
            )
        }
    }

    @Composable
    private fun FeatureFlagField(
        value: Boolean,
        label: String,
        description: String,
        onValueChange: (Boolean) -> Unit,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(
                checked = value,
                onCheckedChange = onValueChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ChatTheme.colors.accentPrimary,
                    checkedTrackColor = ChatTheme.colors.accentPrimary.copy(alpha = 0.5f),
                    uncheckedThumbColor = ChatTheme.colors.textSecondary,
                    uncheckedTrackColor = ChatTheme.colors.textSecondary.copy(alpha = 0.5f),
                ),
            )
            Column {
                Text(
                    text = label,
                    style = ChatTheme.typography.headingMedium,
                    color = ChatTheme.colors.textPrimary,
                )
                Text(
                    text = description,
                    style = ChatTheme.typography.metadataDefault,
                    color = ChatTheme.colors.textSecondary,
                )
            }
        }
    }

    @Composable
    @Preview
    private fun Preview() {
        ChatTheme {
            CustomLoginScreen(
                onBackButtonClick = {},
                onLoginButtonClick = {},
            )
        }
    }

    private fun openChannels() {
        if (settings.isAdaptiveLayoutEnabled) {
            startActivity(ChatsActivity.createIntent(this))
        } else {
            startActivity(ChannelsActivity.createIntent(this))
        }
        finish()
    }

    private fun showError(error: Error) {
        Toast.makeText(this, "Login failed: ${error.message}", Toast.LENGTH_SHORT).show()
    }

    private data class FeatureFlag(
        val label: String,
        val description: String,
        val value: Boolean,
        val onValueChange: (Boolean) -> Unit,
    )

    companion object {
        fun createIntent(context: Context): Intent {
            return Intent(context, CustomLoginActivity::class.java)
        }
    }
}
