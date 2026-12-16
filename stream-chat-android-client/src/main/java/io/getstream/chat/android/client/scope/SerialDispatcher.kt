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

package io.getstream.chat.android.client.scope

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.ContinuationInterceptor

/**
 * A view of this scope's dispatcher that starts one coroutine at a time, in the order they were launched.
 * Each call returns an independent view, so coroutines of different views do not wait for each other.
 */
internal fun CoroutineScope.serialDispatcher(): CoroutineDispatcher {
    val dispatcher = coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher ?: Dispatchers.Default
    // A dispatcher that runs coroutines in place cannot be limited. It keeps the launch order of a single thread.
    return if (dispatcher.isDispatchNeeded(coroutineContext)) dispatcher.limitedParallelism(1) else dispatcher
}
