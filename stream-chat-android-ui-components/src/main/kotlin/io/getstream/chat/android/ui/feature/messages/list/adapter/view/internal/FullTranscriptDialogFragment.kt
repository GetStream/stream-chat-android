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

package io.getstream.chat.android.ui.feature.messages.list.adapter.view.internal

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import io.getstream.chat.android.ui.R
import io.getstream.chat.android.ui.databinding.StreamUiFragmentFullTranscriptBinding
import io.getstream.chat.android.ui.utils.extensions.streamThemeInflater

/**
 * The full text of a voice recording transcript, in a bottom sheet.
 */
internal class FullTranscriptDialogFragment : BottomSheetDialogFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = StreamUiFragmentFullTranscriptBinding.inflate(
            requireContext().streamThemeInflater,
            container,
            false,
        )
        ViewCompat.setAccessibilityHeading(binding.title, true)
        binding.transcriptText.text = requireArguments().getString(ARG_TEXT)
        return binding.root
    }

    override fun getTheme(): Int = R.style.StreamUiBottomSheetDialogTheme

    companion object {
        const val TAG: String = "FullTranscriptDialogFragment"
        private const val ARG_TEXT = "text"

        /**
         * Creates the sheet for the transcript [text].
         */
        fun newInstance(text: String): FullTranscriptDialogFragment = FullTranscriptDialogFragment().apply {
            arguments = bundleOf(ARG_TEXT to text)
        }
    }
}
