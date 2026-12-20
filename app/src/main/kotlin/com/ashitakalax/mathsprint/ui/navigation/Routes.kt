package com.ashitakalax.mathsprint.ui.navigation

import kotlinx.serialization.Serializable

/** Every screen, as a type-safe destination. Enums travel as their names. */
sealed interface Route

@Serializable data object ProfilesRoute : Route

/** [profileId] is -1 for a new player. */
@Serializable data class ProfileEditRoute(val profileId: Long = -1) : Route

@Serializable data object HomeRoute : Route

/** Pick a topic for a [mode]: LEARN, PLAY, PRACTICE or QUIZ. */
@Serializable data class TopicsRoute(val mode: String) : Route

@Serializable data class LearnRoute(val topic: String) : Route

@Serializable data class LevelMapRoute(val topic: String) : Route

/** Practice or quiz options for one topic before starting. */
@Serializable data class SetupRoute(val mode: String, val topic: String) : Route

/** A game of questions. [topics] is a comma-separated list of topic names. */
@Serializable
data class GameRoute(
    val mode: String,
    val topics: String,
    val difficulty: String,
    val count: Int = 0,
    val level: Int = 0,
    val timeLimitSeconds: Int = 0,
    val focusTable: Int = 0,
    val ordered: Boolean = false,
) : Route

@Serializable data object TestBuilderRoute : Route

@Serializable data object TablesRoute : Route

@Serializable data object DuelSetupRoute : Route

@Serializable
data class DuelRoute(
    val topics: String,
    val difficultyOne: String,
    val difficultyTwo: String,
    val target: Int,
    val sprintSeconds: Int,
    val faceToFace: Boolean,
) : Route

@Serializable data object OnlineRoute : Route

@Serializable data object PuzzlesRoute : Route

@Serializable data class PuzzleLevelsRoute(val type: String) : Route

@Serializable data class PuzzleRoute(val type: String, val level: Int) : Route

@Serializable data object SolverRoute : Route

@Serializable data object ProgressRoute : Route

@Serializable data object BadgesRoute : Route

@Serializable data object ShopRoute : Route

@Serializable data object SettingsRoute : Route
