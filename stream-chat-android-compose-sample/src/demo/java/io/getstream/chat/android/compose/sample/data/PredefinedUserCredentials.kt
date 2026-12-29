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

package io.getstream.chat.android.compose.sample.data

import io.getstream.chat.android.models.User

/**
 * Contains hardcoded [UserCredentials] for the demo environment.
 */
object PredefinedUserCredentials {

    const val API_KEY: String = "strm_pk_4ca8brzfwkhy"

    val availableUsers: List<UserCredentials> = listOf(
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                "aapostol",
                name = "Aleksandar Apostolov",
                image = "https://ca.slack-edge.com/T02RM6X6B-U05UD37MA1G-f062f8b7afc2-72",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9" +
                ".eyJ1c2VyX2lkIjoiYWFwb3N0b2wifQ.vLKyuv5B2WcyOYp4kbfSod3fdjF6rDL2jp2tso7_Tco",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "jc",
                name = "Jc Miñarro",
                image = "https://ca.slack-edge.com/T02RM6X6B-U011KEXDPB2-891dbb8df64f-128",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamMifQ.zfpysDLZHpgh_AGDWAMfgtmXTwVGat3mWZWtMIcXvvM",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "pvelikov",
                name = "Petar Velikov",
                image = "https://ca.slack-edge.com/T02RM6X6B-U07LDJZRUTG-a4129fed05b6-512",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoicHZlbGlrb3YifQ." +
                "828LNGhE4YzZZEniZOpCUDSAbrg_m2At7EZJYs29E_k",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "andrerego",
                name = "André Rêgo",
                image = "https://ca.slack-edge.com/T02RM6X6B-U083JCB6ZEY-2da235988b74-512",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYW5kcmVyZWdvIn0." +
                "Gr_Q0gS9z4vZDd4mqj0YRP8PcmK2rF6Ccu00zrFN7LY",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "thierry",
                name = "Thierry Schellenbach",
                image = "https://ca.slack-edge.com/T02RM6X6B-U02RM6X6D-g28a1278a98e-128",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidGhpZXJyeSJ9.XQlFiud-i80G9W5RpwChew10TDARI29zRUXrlgISxl4",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "tommaso",
                name = "Tommaso Barbugli",
                image = "https://ca.slack-edge.com/T02RM6X6B-U02U7SJP4-0f65a5997877-128",
                language = "en",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidG9tbWFzbyJ9.w-AcazXO8DRUvIphAU3iIwJHbvxmKNRWWrRkxKVavDg",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "kanat",
                name = "Kanat",
                image = "https://ca.slack-edge.com/T02RM6X6B-U034NG4FPNG-688fab30cc42-72",
                language = "fr",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoia2FuYXQifQ.TRsGRbEq90I1-9LwNqSXcMHk7gG6xxv1BvNi59jsDwc",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "kanat_ninja",
                name = "Kanat Ninja",
                image = "https://getstream.io/static/a4ba18b7dc1eedfa3ea4edbac74ce5e4/a3911/kanat-kiialbaev.webp",
            ),

            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoia2FuYXRfbmluamEifQ.vnSuvtSJVbPbsdfkqH67_xttOcojfKcGAlnOrXYIW18",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "dnovak",
                name = "Luke Skywalker",
                image = "https://vignette.wikia.nocookie.net/starwars/images/2/20/LukeTLJ.jpg",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9" +
                ".eyJ1c2VyX2lkIjoiZG5vdmFrIn0.if-vgJT6DaKbzsk_x2TLpGSelR8gbT5OLK2tH4UMo2E",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "amit",
                name = "Leia Organa",
                image = "https://vignette.wikia.nocookie.net/starwars/images/f/fc/Leia_Organa_TLJ.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYW1pdCJ9.uYx78myaL_5vv-7jpFFZvenXtc-dR2wcLA7hNQVDpFM",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "belal",
                name = "Han Solo",
                image = "https://vignette.wikia.nocookie.net/starwars/images/e/e2/TFAHanSolo.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYmVsYWwifQ.LOA6OcVsChEho9e-8_kcqN_rcwKFmPvwj10yOE4SpH8",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "dmitrii",
                name = "Lando Calrissian",
                image = "https://vignette.wikia.nocookie.net/starwars/images/8/8f/Lando_ROTJ.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZG1pdHJpaSJ9.GiWDIQs_cW7IV9sIaw68mvOZRb7RaXRAqHKR6roP9fw",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "filip",
                name = "Chewbacca",
                image = "https://vignette.wikia.nocookie.net/starwars/images/4/48/Chewbacca_TLJ.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZmlsaXAifQ.weY-24OoKY5USpCqXI_-8jg8TeL47NEbUVRzpc_2u_I",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "jaewoong",
                name = "C-3PO",
                image = "https://vignette.wikia.nocookie.net/starwars/images/3/3f/C-3PO_TLJ_Card_Trader_Award_Card.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamFld29vbmcifQ.Tz58FcPmXq_eete21sn1sjjBeQh0a7YDEuGLXNH3zas",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "oleg",
                name = "R2-D2",
                image = "https://vignette.wikia.nocookie.net/starwars/images/e/eb/ArtooTFA2-Fathead.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoib2xlZyJ9.464tt3HqdqsaYBtg1PgOQh_K8-lLU93xEyF0zIMQS-o",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "rafal",
                name = "Anakin Skywalker",
                image = "https://vignette.wikia.nocookie.net/starwars/images/6/6f/Anakin_Skywalker_RotS.png",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoicmFmYWwifQ.lmUfdndcf4OGGzSRdFaJHaiTPSFn2EoJykk5nXADMoI",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "samuel",
                name = "Obi-Wan Kenobi",
                image = "https://vignette.wikia.nocookie.net/starwars/images/4/4e/ObiWanHS-SWE.jpg",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoic2FtdWVsIn0.ZJRamQNY13Opa6KUUhzqgZUtaWh86w3vCw1hAWPz5fw",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "leandro",
                name = "Padmé Amidala",
                image = "https://vignette.wikia.nocookie.net/starwars/images/b/b2/Padmegreenscrshot.jpg",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibGVhbmRybyJ9.lt2lPexQ6g-80VM1RQZKACVDrjxFXLrimXJTWYWhTKo",
        ),
        UserCredentials(
            apiKey = API_KEY,
            user = User(
                id = "marton",
                name = "Qui-Gon Jinn",
                image = "https://vignette.wikia.nocookie.net/starwars/images/f/f6/Qui-Gon_Jinn_Headshot_TPM.jpg",
            ),
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibWFydG9uIn0.taQSLITOml0QXkVyK1T4Lvn6E92pb_L2IYQ_34YT2B8",
        ),
    )
}
