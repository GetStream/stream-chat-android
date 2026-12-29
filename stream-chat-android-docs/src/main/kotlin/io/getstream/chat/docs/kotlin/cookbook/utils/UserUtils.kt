package io.getstream.chat.docs.kotlin.cookbook.utils

import io.getstream.chat.android.client.ChatClient
import io.getstream.chat.android.models.InitializationState
import io.getstream.chat.android.models.User
import kotlinx.coroutines.flow.transformWhile

suspend fun connectUser() {
    ChatClient.instance().run {
        clientState.initializationState
            .transformWhile {
                emit(it)
                it != InitializationState.COMPLETE
            }
            .collect {
                if (it == InitializationState.NOT_INITIALIZED) {
                    connectUser(userCredentials.user, userCredentials.token)
                        .enqueue { result ->
                            result.onSuccess { }
                            result.onError { }
                        }
                }
            }
    }
}

val userCredentials = UserCredentials(
    apiKey = "strm_pk_4ca8brzfwkhy",
    user = User(
        id = "filip",
        name = "Chewbacca",
        image = "https://vignette.wikia.nocookie.net/starwars/images/4/48/Chewbacca_TLJ.png",
    ),
    token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZmlsaXAifQ.weY-24OoKY5USpCqXI_-8jg8TeL47NEbUVRzpc_2u_I",
)

data class UserCredentials(
    val apiKey: String,
    val user: User,
    val token: String,
)
