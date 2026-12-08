package com.microintel.evl.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.microintel.evl.R

/** Bootstrap Icons (https://icons.getbootstrap.com, MIT) as vector drawables. */
object Ic {
    val home = R.drawable.bi_house
    val homeFill = R.drawable.bi_house_fill
    val lists = R.drawable.bi_grid
    val listsFill = R.drawable.bi_grid_fill
    val review = R.drawable.bi_arrow_repeat
    val chart = R.drawable.bi_bar_chart
    val chartFill = R.drawable.bi_bar_chart_fill
    val volume = R.drawable.bi_volume_up
    val mute = R.drawable.bi_volume_mute
    val check = R.drawable.bi_check_lg
    val x = R.drawable.bi_x_lg
    val back = R.drawable.bi_chevron_left
    val chevron = R.drawable.bi_chevron_right
    val flame = R.drawable.bi_fire
    val search = R.drawable.bi_search
    val cards = R.drawable.bi_card_text
    val quiz = R.drawable.bi_question_circle
    val spell = R.drawable.bi_keyboard
    val mixed = R.drawable.bi_shuffle
    val play = R.drawable.bi_play_fill
    val alert = R.drawable.bi_exclamation_circle
    val tools = R.drawable.bi_briefcase
    val toolsFill = R.drawable.bi_briefcase_fill
    val worksheet = R.drawable.bi_file_earmark_text
    val reels = R.drawable.bi_play_circle
    val reelsFill = R.drawable.bi_play_circle_fill
    val download = R.drawable.bi_download
    val upload = R.drawable.bi_upload
    val copy = R.drawable.bi_copy
    val inbox = R.drawable.bi_inbox
    val family = R.drawable.bi_diagram_3
    val share = R.drawable.bi_share
    val stars = R.drawable.bi_stars
    val open = R.drawable.bi_box_arrow_up_right
    val wifiOff = R.drawable.bi_wifi_off
    val trash = R.drawable.bi_trash
    val checkCircle = R.drawable.bi_check_circle_fill
}

/** Reward icon names used by the rewards engine (same names as bicons.js). */
fun biRes(name: String): Int = when (name) {
    "fire" -> R.drawable.bi_fire
    "clover" -> R.drawable.bi_clover
    "rocket" -> R.drawable.bi_rocket
    "snow" -> R.drawable.bi_snow
    "goal" -> R.drawable.bi_bullseye
    "up" -> R.drawable.bi_arrow_up_circle_fill
    "trophy" -> R.drawable.bi_trophy_fill
    "award" -> R.drawable.bi_award_fill
    "gift" -> R.drawable.bi_gift_fill
    "lock" -> R.drawable.bi_lock_fill
    "check" -> R.drawable.bi_check_circle_fill
    "stars" -> R.drawable.bi_stars
    "star" -> R.drawable.bi_star_fill
    "perfect" -> R.drawable.bi_patch_check_fill
    else -> R.drawable.bi_stars
}

@Composable
fun Bi(@DrawableRes res: Int, size: Dp = 22.dp, tint: Color = C.text, modifier: Modifier = Modifier) {
    Icon(painterResource(res), contentDescription = null, tint = tint, modifier = modifier.size(size))
}
