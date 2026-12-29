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

package io.getstream.chat.ui.sample.application

import io.getstream.chat.android.PrivacySettings
import io.getstream.chat.android.ReadReceipts
import io.getstream.chat.android.TypingIndicators
import io.getstream.chat.ui.sample.data.user.SampleUser

object AppConfig {
    const val apiKey: String = "strm_pk_4ca8brzfwkhy"
    const val apiUrl: String = "chat-us-east-staging.stream-io-api.com"
    const val apiTimeout: Int = 6000
    const val cndTimeout: Int = 30000

    val availableUsers: List<SampleUser> = listOf(
        SampleUser(
            apiKey = apiKey,
            id = "aapostol",
            name = "Aleksandar Apostolov",
            image = "https://ca.slack-edge.com/T02RM6X6B-U05UD37MA1G-f062f8b7afc2-72",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYWFwb3N0b2wifQ.vLKyuv5B2WcyOYp4kbfSod3fdjF6rDL2jp2tso7_Tco",
            language = "de",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "jc",
            name = "Jc Miñarro",
            image = "https://ca.slack-edge.com/T02RM6X6B-U011KEXDPB2-891dbb8df64f-128",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamMifQ.zfpysDLZHpgh_AGDWAMfgtmXTwVGat3mWZWtMIcXvvM",
            language = "es",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "pvelikov",
            name = "Petar Velikov",
            image = "https://ca.slack-edge.com/T02RM6X6B-U07LDJZRUTG-a4129fed05b6-512",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoicHZlbGlrb3YifQ.828LNGhE4YzZZEniZOpCUDSAbrg_m2At7EZJYs29E_k",
            language = "en",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "andrerego",
            name = "André Rêgo",
            image = "https://ca.slack-edge.com/T02RM6X6B-U083JCB6ZEY-2da235988b74-512",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYW5kcmVyZWdvIn0.Gr_Q0gS9z4vZDd4mqj0YRP8PcmK2rF6Ccu00zrFN7LY",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "thierry",
            name = "Thierry Schellenbach",
            image = "https://ca.slack-edge.com/T02RM6X6B-U02RM6X6D-g28a1278a98e-128",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidGhpZXJyeSJ9.XQlFiud-i80G9W5RpwChew10TDARI29zRUXrlgISxl4",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "tommaso",
            name = "Tommaso Barbugli",
            image = "https://ca.slack-edge.com/T02RM6X6B-U02U7SJP4-0f65a5997877-128",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidG9tbWFzbyJ9.w-AcazXO8DRUvIphAU3iIwJHbvxmKNRWWrRkxKVavDg",
            language = "en",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "kanat",
            name = "Kanat",
            image = "https://ca.slack-edge.com/T02RM6X6B-U034NG4FPNG-688fab30cc42-72",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoia2FuYXQifQ.TRsGRbEq90I1-9LwNqSXcMHk7gG6xxv1BvNi59jsDwc",
            language = "fr",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "kanat_ninja",
            name = "Kanat Ninja",
            image = "https://getstream.io/static/a4ba18b7dc1eedfa3ea4edbac74ce5e4/a3911/kanat-kiialbaev.webp",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoia2FuYXRfbmluamEifQ.vnSuvtSJVbPbsdfkqH67_xttOcojfKcGAlnOrXYIW18",
            privacySettings = PrivacySettings(
                typingIndicators = TypingIndicators(enabled = false),
                readReceipts = ReadReceipts(enabled = false),
            ),
        ),
        SampleUser(
            apiKey = apiKey,
            id = "dnovak",
            name = "Luke Skywalker",
            image = "https://vignette.wikia.nocookie.net/starwars/images/2/20/LukeTLJ.jpg",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZG5vdmFrIn0.if-vgJT6DaKbzsk_x2TLpGSelR8gbT5OLK2tH4UMo2E",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "amit",
            name = "Leia Organa",
            image = "https://vignette.wikia.nocookie.net/starwars/images/f/fc/Leia_Organa_TLJ.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYW1pdCJ9.uYx78myaL_5vv-7jpFFZvenXtc-dR2wcLA7hNQVDpFM",
            language = "hi",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "belal",
            name = "Han Solo",
            image = "https://vignette.wikia.nocookie.net/starwars/images/e/e2/TFAHanSolo.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYmVsYWwifQ.LOA6OcVsChEho9e-8_kcqN_rcwKFmPvwj10yOE4SpH8",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "dmitrii",
            name = "Lando Calrissian",
            image = "https://vignette.wikia.nocookie.net/starwars/images/8/8f/Lando_ROTJ.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZG1pdHJpaSJ9.GiWDIQs_cW7IV9sIaw68mvOZRb7RaXRAqHKR6roP9fw",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "filip",
            name = "Chewbacca",
            image = "https://vignette.wikia.nocookie.net/starwars/images/4/48/Chewbacca_TLJ.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZmlsaXAifQ.weY-24OoKY5USpCqXI_-8jg8TeL47NEbUVRzpc_2u_I",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "jaewoong",
            name = "C-3PO",
            image = "https://vignette.wikia.nocookie.net/starwars/images/3/3f/C-3PO_TLJ_Card_Trader_Award_Card.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamFld29vbmcifQ.Tz58FcPmXq_eete21sn1sjjBeQh0a7YDEuGLXNH3zas",
            language = "ko",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "oleg",
            name = "R2-D2",
            image = "https://vignette.wikia.nocookie.net/starwars/images/e/eb/ArtooTFA2-Fathead.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoib2xlZyJ9.464tt3HqdqsaYBtg1PgOQh_K8-lLU93xEyF0zIMQS-o",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "rafal",
            name = "Anakin Skywalker",
            image = "https://vignette.wikia.nocookie.net/starwars/images/6/6f/Anakin_Skywalker_RotS.png",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoicmFmYWwifQ.lmUfdndcf4OGGzSRdFaJHaiTPSFn2EoJykk5nXADMoI",
            language = "pl",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "samuel",
            name = "Obi-Wan Kenobi",
            image = "https://vignette.wikia.nocookie.net/starwars/images/4/4e/ObiWanHS-SWE.jpg",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoic2FtdWVsIn0.ZJRamQNY13Opa6KUUhzqgZUtaWh86w3vCw1hAWPz5fw",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "leandro",
            name = "Padmé Amidala",
            image = "https://vignette.wikia.nocookie.net/starwars/images/b/b2/Padmegreenscrshot.jpg",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibGVhbmRybyJ9.lt2lPexQ6g-80VM1RQZKACVDrjxFXLrimXJTWYWhTKo",
            language = "pt",
        ),
        SampleUser(
            apiKey = apiKey,
            id = "marton",
            name = "Qui-Gon Jinn",
            image = "https://vignette.wikia.nocookie.net/starwars/images/f/f6/Qui-Gon_Jinn_Headshot_TPM.jpg",
            token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibWFydG9uIn0.taQSLITOml0QXkVyK1T4Lvn6E92pb_L2IYQ_34YT2B8",
        ),
    )
}
