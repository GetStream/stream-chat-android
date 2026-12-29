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

package io.getstream.chat.android.guides.login

import io.getstream.chat.android.models.User

/**
 * Contains hardcoded [LoginUser] for the demo environment.
 */
object LoginUsers {

    fun createUsers(): List<LoginUser> {
        return listOf(
            LoginUser(
                user = User(
                    id = "jc",
                    name = "Jc Miñarro",
                    image = "https://ca.slack-edge.com/T02RM6X6B-U011KEXDPB2-891dbb8df64f-128",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamMifQ.zfpysDLZHpgh_AGDWAMfgtmXTwVGat3mWZWtMIcXvvM",
            ),
            LoginUser(
                user = User(
                    id = "thierry",
                    name = "Thierry Schellenbach",
                    image = "https://ca.slack-edge.com/T02RM6X6B-U02RM6X6D-g28a1278a98e-128",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidGhpZXJyeSJ9.XQlFiud-i80G9W5RpwChew10TDARI29zRUXrlgISxl4",
            ),
            LoginUser(
                user = User(
                    id = "tommaso",
                    name = "Tommaso Barbugli",
                    image = "https://ca.slack-edge.com/T02RM6X6B-U02U7SJP4-0f65a5997877-128",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoidG9tbWFzbyJ9.w-AcazXO8DRUvIphAU3iIwJHbvxmKNRWWrRkxKVavDg",
            ),
            LoginUser(
                user = User(
                    id = "kanat",
                    name = "Kanat",
                    image = "https://ca.slack-edge.com/T02RM6X6B-U034NG4FPNG-688fab30cc42-72",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoia2FuYXQifQ.TRsGRbEq90I1-9LwNqSXcMHk7gG6xxv1BvNi59jsDwc",
            ),
            LoginUser(
                user = User(
                    id = "amit",
                    name = "Leia Organa",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/f/fc/Leia_Organa_TLJ.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYW1pdCJ9.uYx78myaL_5vv-7jpFFZvenXtc-dR2wcLA7hNQVDpFM",
            ),
            LoginUser(
                user = User(
                    id = "belal",
                    name = "Han Solo",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/e/e2/TFAHanSolo.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiYmVsYWwifQ.LOA6OcVsChEho9e-8_kcqN_rcwKFmPvwj10yOE4SpH8",
            ),
            LoginUser(
                user = User(
                    id = "dmitrii",
                    name = "Lando Calrissian",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/8/8f/Lando_ROTJ.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZG1pdHJpaSJ9.GiWDIQs_cW7IV9sIaw68mvOZRb7RaXRAqHKR6roP9fw",
            ),
            LoginUser(
                user = User(
                    id = "filip",
                    name = "Chewbacca",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/4/48/Chewbacca_TLJ.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiZmlsaXAifQ.weY-24OoKY5USpCqXI_-8jg8TeL47NEbUVRzpc_2u_I",
            ),
            LoginUser(
                user = User(
                    id = "jaewoong",
                    name = "C-3PO",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/3/3f/" +
                        "C-3PO_TLJ_Card_Trader_Award_Card.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoiamFld29vbmcifQ.Tz58FcPmXq_eete21sn1sjjBeQh0a7YDEuGLXNH3zas",
            ),
            LoginUser(
                user = User(
                    id = "oleg",
                    name = "R2-D2",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/e/eb/ArtooTFA2-Fathead.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoib2xlZyJ9.464tt3HqdqsaYBtg1PgOQh_K8-lLU93xEyF0zIMQS-o",
            ),
            LoginUser(
                user = User(
                    id = "rafal",
                    name = "Anakin Skywalker",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/6/6f/Anakin_Skywalker_RotS.png",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoicmFmYWwifQ.lmUfdndcf4OGGzSRdFaJHaiTPSFn2EoJykk5nXADMoI",
            ),
            LoginUser(
                user = User(
                    id = "samuel",
                    name = "Obi-Wan Kenobi",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/4/4e/ObiWanHS-SWE.jpg",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoic2FtdWVsIn0.ZJRamQNY13Opa6KUUhzqgZUtaWh86w3vCw1hAWPz5fw",
            ),
            LoginUser(
                user = User(
                    id = "leandro",
                    name = "Padmé Amidala",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/b/b2/Padmegreenscrshot.jpg",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibGVhbmRybyJ9.lt2lPexQ6g-80VM1RQZKACVDrjxFXLrimXJTWYWhTKo",
            ),
            LoginUser(
                user = User(
                    id = "marton",
                    name = "Qui-Gon Jinn",
                    image = "https://vignette.wikia.nocookie.net/starwars/images/f/f6/Qui-Gon_Jinn_Headshot_TPM.jpg",
                ),
                token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VyX2lkIjoibWFydG9uIn0.taQSLITOml0QXkVyK1T4Lvn6E92pb_L2IYQ_34YT2B8",
            ),
        )
    }
}
