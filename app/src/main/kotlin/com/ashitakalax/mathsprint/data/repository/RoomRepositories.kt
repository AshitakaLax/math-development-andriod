package com.ashitakalax.mathsprint.data.repository

import androidx.room.withTransaction
import com.ashitakalax.mathsprint.data.db.AchievementUnlock
import com.ashitakalax.mathsprint.data.db.CosmeticUnlock
import com.ashitakalax.mathsprint.data.db.FactMastery
import com.ashitakalax.mathsprint.data.db.GameSession
import com.ashitakalax.mathsprint.data.db.MathSprintDatabase
import com.ashitakalax.mathsprint.data.db.PuzzleProgress
import com.ashitakalax.mathsprint.data.db.StatsRow
import com.ashitakalax.mathsprint.data.db.UserProfile
import com.ashitakalax.mathsprint.domain.gamification.AppTheme
import com.ashitakalax.mathsprint.domain.gamification.Avatar
import com.ashitakalax.mathsprint.domain.gamification.Badge
import com.ashitakalax.mathsprint.domain.gamification.ProgressStats
import com.ashitakalax.mathsprint.domain.gamification.Streak
import com.ashitakalax.mathsprint.domain.model.Difficulty
import com.ashitakalax.mathsprint.domain.model.GameMode
import com.ashitakalax.mathsprint.domain.practice.FactStat
import com.ashitakalax.mathsprint.domain.repository.AchievementRepository
import com.ashitakalax.mathsprint.domain.repository.BadgeUnlock
import com.ashitakalax.mathsprint.domain.repository.CosmeticRepository
import com.ashitakalax.mathsprint.domain.repository.FactResult
import com.ashitakalax.mathsprint.domain.repository.LevelProgress
import com.ashitakalax.mathsprint.domain.repository.LevelRepository
import com.ashitakalax.mathsprint.domain.repository.Profile
import com.ashitakalax.mathsprint.domain.repository.ProfileRepository
import com.ashitakalax.mathsprint.domain.repository.ProgressRepository
import com.ashitakalax.mathsprint.domain.repository.SessionRecord
import com.ashitakalax.mathsprint.domain.usecase.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RoomProfileRepository @Inject constructor(
    private val db: MathSprintDatabase,
    private val clock: Clock,
) : ProfileRepository {
    private val dao = db.profiles()

    override fun profiles(): Flow<List<Profile>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun profile(id: Long): Flow<Profile?> = dao.observe(id).map { it?.toDomain() }

    override suspend fun get(id: Long): Profile? = dao.get(id)?.toDomain()

    override suspend fun create(name: String, avatar: Avatar, gradeLevel: Int): Long =
        dao.insert(UserProfile(name = name.trim(), avatarId = avatar.ordinal, gradeLevel = gradeLevel, createdAt = clock.now()))

    override suspend fun update(id: Long, name: String, avatar: Avatar, gradeLevel: Int) {
        val current = dao.get(id) ?: return
        dao.update(current.copy(name = name.trim(), avatarId = avatar.ordinal, gradeLevel = gradeLevel))
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun addDiamonds(id: Long, amount: Int) = dao.addDiamonds(id, amount)

    override suspend fun spendDiamonds(id: Long, amount: Int): Boolean = dao.spendDiamonds(id, amount) == 1

    override suspend fun recordActivity(id: Long, today: LocalDate): Streak = db.withTransaction {
        val profile = dao.get(id) ?: return@withTransaction Streak(0, 0, null)
        val next = profile.streak().afterActivity(today)
        dao.setStreak(id, next.current, next.longest, today.toEpochDay())
        next
    }

    override suspend fun setTheme(id: Long, theme: AppTheme) = dao.setTheme(id, theme.name)

    override suspend fun buyHints(id: Long, count: Int, price: Int): Boolean = db.withTransaction {
        if (dao.spendDiamonds(id, price) != 1) return@withTransaction false
        dao.addHints(id, count)
        true
    }

    override suspend fun useHint(id: Long): Boolean = dao.useHint(id) == 1
}

private fun UserProfile.streak() = Streak(currentStreak, longestStreak, lastActiveDay?.let(LocalDate::ofEpochDay))

internal fun UserProfile.toDomain() = Profile(
    id = id,
    name = name,
    avatar = Avatar.byId(avatarId),
    gradeLevel = gradeLevel,
    diamonds = diamonds,
    streak = streak(),
    activeTheme = AppTheme.entries.firstOrNull { it.name == theme } ?: AppTheme.SUNNY,
    extraHints = extraHints,
)

@Singleton
class RoomProgressRepository @Inject constructor(private val db: MathSprintDatabase) : ProgressRepository {
    private val sessions = db.sessions()
    private val facts = db.facts()

    override suspend fun saveSession(record: SessionRecord): Long = sessions.insert(
        GameSession(
            profileId = record.profileId,
            mode = record.mode.name,
            topic = record.topic,
            difficulty = record.difficulty.name,
            totalQuestions = record.totalQuestions,
            correctCount = record.correctCount,
            wrongCount = record.wrongCount,
            durationMs = record.durationMs,
            diamondsEarned = record.diamondsEarned,
            timestamp = record.timestamp,
            won = record.won,
        ),
    )

    override fun sessions(profileId: Long): Flow<List<SessionRecord>> = sessions.observe(profileId).map { it.map(::toRecord) }

    override fun sessions(profileId: Long, mode: GameMode): Flow<List<SessionRecord>> =
        sessions.observe(profileId, mode.name).map { it.map(::toRecord) }

    override suspend fun factStats(profileId: Long, prefix: String): List<FactStat> = facts.withPrefix(profileId, prefix).map(::toStat)

    override fun factStatsFlow(profileId: Long, prefix: String): Flow<List<FactStat>> =
        facts.observeWithPrefix(profileId, prefix).map { it.map(::toStat) }

    override suspend fun recordFacts(profileId: Long, results: List<FactResult>) {
        if (results.isEmpty()) return
        db.withTransaction {
            val known = facts.get(profileId, results.map { it.factKey }.distinct()).associate { it.factKey to toStat(it) }.toMutableMap()
            for (r in results) {
                known[r.factKey] = (known[r.factKey] ?: FactStat.empty(r.factKey)).plus(r.correct, r.responseMs, r.at)
            }
            facts.upsert(known.values.map { FactMastery(profileId, it.factKey, it.attempts, it.correct, it.avgResponseMs, it.lastPracticedAt) })
        }
    }

    override suspend fun stats(profileId: Long): ProgressStats = sessions.stats(profileId).toDomain()

    override suspend fun hasSession(profileId: Long, mode: GameMode, from: Long, until: Long): Boolean =
        sessions.exists(profileId, mode.name, from, until)

    private fun toRecord(s: GameSession) = SessionRecord(
        id = s.id,
        profileId = s.profileId,
        mode = GameMode.entries.firstOrNull { it.name == s.mode } ?: GameMode.PRACTICE,
        topic = s.topic,
        difficulty = Difficulty.entries.firstOrNull { it.name == s.difficulty } ?: Difficulty.BEGINNER,
        totalQuestions = s.totalQuestions,
        correctCount = s.correctCount,
        wrongCount = s.wrongCount,
        durationMs = s.durationMs,
        diamondsEarned = s.diamondsEarned,
        timestamp = s.timestamp,
        won = s.won,
    )

    private fun toStat(f: FactMastery) = FactStat(f.factKey, f.attempts, f.correct, f.avgResponseMs, f.lastPracticedAt)

    private fun StatsRow.toDomain() = ProgressStats(
        problemsSolved = problemsSolved,
        fractionsCorrect = fractionsCorrect,
        perfectQuizzes = perfectQuizzes,
        perfectTimesTableRuns = perfectTimesTableRuns,
        testsAced = testsAced,
        playStars = playStars,
        sudokusSolved = sudokusSolved,
        bigSlidingSolved = bigSlidingSolved,
        puzzleTypesSolved = puzzleTypesSolved,
        duelWins = duelWins,
        dailyChallenges = dailyChallenges,
        diamondsEarned = diamondsEarned,
    )
}

@Singleton
class RoomLevelRepository @Inject constructor(private val db: MathSprintDatabase) : LevelRepository {
    private val dao = db.levels()

    override fun progress(profileId: Long, track: String): Flow<List<LevelProgress>> = dao.observe(profileId, track).map { it.map(::toDomain) }

    override fun allProgress(profileId: Long): Flow<List<LevelProgress>> = dao.observeAll(profileId).map { it.map(::toDomain) }

    override suspend fun get(profileId: Long, track: String, level: Int): LevelProgress? = dao.get(profileId, track, level)?.let(::toDomain)

    override suspend fun record(progress: LevelProgress) = db.withTransaction {
        val old = dao.get(progress.profileId, progress.track, progress.level)
        dao.upsert(
            PuzzleProgress(
                profileId = progress.profileId,
                track = progress.track,
                level = progress.level,
                completed = progress.completed || old?.completed == true,
                bestTimeMs = minOfNotNull(old?.bestTimeMs, progress.bestTimeMs.takeIf { progress.completed }),
                bestMoves = minOfNotNull(old?.bestMoves, progress.bestMoves.takeIf { progress.completed }),
                stars = maxOf(old?.stars ?: 0, progress.stars),
            ),
        )
    }

    private fun toDomain(p: PuzzleProgress) = LevelProgress(p.profileId, p.track, p.level, p.completed, p.bestTimeMs, p.bestMoves, p.stars)

    private fun <T : Comparable<T>> minOfNotNull(a: T?, b: T?): T? = when {
        a == null -> b
        b == null -> a
        else -> minOf(a, b)
    }
}

@Singleton
class RoomAchievementRepository @Inject constructor(private val db: MathSprintDatabase) : AchievementRepository {
    private val dao = db.achievements()

    override fun unlocked(profileId: Long): Flow<List<BadgeUnlock>> = dao.observe(profileId).map { list ->
        list.mapNotNull { u -> Badge.entries.firstOrNull { it.name == u.badge }?.let { BadgeUnlock(it, u.unlockedAt) } }
    }

    override suspend fun unlock(profileId: Long, badges: Set<Badge>, at: Long): List<Badge> {
        if (badges.isEmpty()) return emptyList()
        val ordered = badges.sortedBy { it.ordinal }
        val ids = dao.insert(ordered.map { AchievementUnlock(profileId, it.name, at) })
        return ordered.filterIndexed { i, _ -> ids[i] != -1L }
    }
}

@Singleton
class RoomCosmeticRepository @Inject constructor(
    private val db: MathSprintDatabase,
    private val clock: Clock,
) : CosmeticRepository {
    private val dao = db.cosmetics()

    override fun owned(profileId: Long): Flow<Set<String>> = dao.observe(profileId).map { it.toSet() }

    override suspend fun buy(profileId: Long, itemId: String, price: Int): Boolean = db.withTransaction {
        if (dao.owns(profileId, itemId)) return@withTransaction true
        if (price > 0 && db.profiles().spendDiamonds(profileId, price) != 1) return@withTransaction false
        dao.insert(CosmeticUnlock(profileId, itemId, clock.now()))
        true
    }
}

/** The ids the shop uses for themes and avatars. */
object CosmeticIds {
    fun theme(theme: AppTheme) = "theme:${theme.name}"
    fun avatar(avatar: Avatar) = "avatar:${avatar.name}"

    fun ownsTheme(owned: Set<String>, theme: AppTheme) = theme.price == 0 || theme(theme) in owned
    fun ownsAvatar(owned: Set<String>, avatar: Avatar) = avatar.price == 0 || avatar(avatar) in owned
}
