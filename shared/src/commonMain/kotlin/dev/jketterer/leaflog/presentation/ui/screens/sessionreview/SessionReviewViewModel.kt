package dev.jketterer.leaflog.presentation.ui.screens.sessionreview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jketterer.leaflog.data.local.ImageStorage
import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.domain.models.Session
import dev.jketterer.leaflog.domain.models.Steep
import dev.jketterer.leaflog.domain.models.Tea
import dev.jketterer.leaflog.domain.models.toggled
import dev.jketterer.leaflog.domain.repositories.BrewingVesselRepository
import dev.jketterer.leaflog.domain.repositories.TastingTagRepository
import dev.jketterer.leaflog.domain.repositories.TeaRepository
import dev.jketterer.leaflog.domain.repositories.TeaSessionRepository
import dev.jketterer.leaflog.domain.repositories.TeaTypeRepository
import dev.jketterer.leaflog.domain.usecases.session.CompareWithBestUseCase
import dev.jketterer.leaflog.domain.usecases.session.EditSessionUseCase
import dev.jketterer.leaflog.domain.usecases.session.EditSteepUseCase
import dev.jketterer.leaflog.domain.usecases.session.VsBest
import dev.jketterer.leaflog.presentation.ui.components.session.TeaHeaderInfo
import dev.jketterer.leaflog.presentation.ui.messages.UiMessages
import dev.jketterer.leaflog.presentation.ui.navigation.NavRoute
import dev.jketterer.leaflog.presentation.ui.viewmodel.DebouncedSave
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import leaf_log.shared.generated.resources.Res
import leaf_log.shared.generated.resources.couldnt_create_tag
import leaf_log.shared.generated.resources.couldnt_load_session
import leaf_log.shared.generated.resources.couldnt_save_changes
import leaf_log.shared.generated.resources.couldnt_save_photo
import leaf_log.shared.generated.resources.failure_not_found
import kotlin.uuid.Uuid

class SessionReviewViewModel(
    private val route: NavRoute.SessionReviewRoute,
    private val teaSessionRepository: TeaSessionRepository,
    private val teaRepository: TeaRepository,
    private val teaTypeRepository: TeaTypeRepository,
    private val brewingVesselRepository: BrewingVesselRepository,
    private val tastingTagRepository: TastingTagRepository,
    private val imageStorage: ImageStorage,
    private val editSessionUseCase: EditSessionUseCase,
    private val editSteepUseCase: EditSteepUseCase,
    private val compareWithBestUseCase: CompareWithBestUseCase,
    appScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow(SessionReviewState(header = route.header))
    val state: StateFlow<SessionReviewState> = _state.asStateFlow()

    private val _navigationEvents = Channel<SessionReviewNavEvent>()
    val navigationEvents = _navigationEvents.receiveAsFlow()

    val messages = UiMessages<Nothing>()

    // A save rewrites the session and rebuilds the tea's stats, too much to do per keystroke
    private val notesSave = DebouncedSave(appScope)
    private val steepNotesSave = DebouncedSave(appScope)

    init {
        load()
    }

    fun onIntent(intent: SessionReviewIntent) {
        when (intent) {
            is SessionReviewIntent.NotesChanged -> {
                val notes = intent.notes
                _state.update { it.copy(notes = notes) }
                notesSave.schedule { saveSession { it.copy(notes = notes) } }
            }

            is SessionReviewIntent.PhotoAdded -> addPhoto(intent.imageBytes)
            is SessionReviewIntent.PhotoRemoved -> removePhoto(intent.path)
            is SessionReviewIntent.SteepClicked -> openSteep(intent.steepId)
            is SessionReviewIntent.SteepRatingChanged -> {
                val id = _state.value.editingSteepId ?: return
                _state.update { it.copy(editRating = intent.rating) }
                editSteep(id) { it.copy(rating = _state.value.editRating.takeIf { r -> r > 0f }) }
            }

            is SessionReviewIntent.SteepNotesChanged -> {
                val id = _state.value.editingSteepId ?: return
                val notes = intent.notes
                _state.update { it.copy(editNotes = notes) }
                steepNotesSave.schedule { saveSteep(id) { it.copy(notes = notes) } }
            }

            is SessionReviewIntent.SteepTagToggled -> toggleTag(intent.tagId)
            is SessionReviewIntent.SteepTagCreated -> createTag(intent.name)
            is SessionReviewIntent.SteepParametersChanged -> {
                val id = _state.value.editingSteepId ?: return
                editSteep(id) {
                    it.withBrewedTime(intent.brewedTime)
                        .copy(temperatureCelsius = intent.temperatureCelsius, waterQuantityMl = intent.waterQuantityMl)
                }
            }

            is SessionReviewIntent.DismissSteepEdit -> _state.update { it.copy(editingSteepId = null) }
            is SessionReviewIntent.Done -> viewModelScope.launch {
                notesSave.flush()
                steepNotesSave.flush()
                _navigationEvents.send(SessionReviewNavEvent.NavigateToHome(route.sessionId))
            }
        }
    }

    private fun firstSteepId() = route.sessionId

    private fun load() {
        viewModelScope.launch {
            try {
                val session = teaSessionRepository.getSessionOfSteep(route.sessionId)
                if (session == null) {
                    _state.update { it.copy(isLoading = false) }
                    messages.show(Res.string.failure_not_found)
                    return@launch
                }
                val vsBest = compareWithBestUseCase(session)
                val bestVesselId = (vsBest as? VsBest.Versus)?.best?.session?.vesselId
                val tea = teaRepository.getById(session.session.teaId)
                val vessel = brewingVesselRepository.getById(session.session.vesselId)
                _state.update {
                    it.copy(
                        session = session,
                        tea = tea,
                        header = header(session.session.id, tea, vessel),
                        vessel = vessel,
                        bestVessel = bestVesselId?.let { id -> brewingVesselRepository.getById(id) },
                        vsBest = vsBest,
                        notes = session.session.notes ?: "",
                        vocabulary = tastingTagRepository.getAll(),
                        isLoading = false,
                    )
                }
                followTea(session.session.id, session.session.teaId)
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false) }
                messages.failure(e, Res.string.couldnt_load_session)
            }
        }
    }

    // Kept current, so details filled in from the card take it away on return, a new name included
    private fun followTea(sessionId: String, teaId: String) {
        viewModelScope.launch {
            teaRepository.getByIdFlow(teaId)
                // Every rating rewrites the tea's average, which nothing here shows
                .distinctUntilChanged { old, new -> old?.copy(averageRating = new?.averageRating) == new }
                .collect { tea ->
                    val header = header(sessionId, tea, _state.value.vessel)
                    _state.update { it.copy(tea = tea, header = header) }
                }
        }
    }

    private suspend fun header(sessionId: String, tea: Tea?, vessel: BrewingVessel?) = TeaHeaderInfo(
        sessionId = sessionId,
        teaName = tea?.name,
        vesselName = vessel?.name,
        colorHex = tea?.let { teaTypeRepository.getById(it.teaTypeId) }?.colorHex,
    )

    private suspend fun saveSession(edit: (Session) -> Session) {
        editSessionUseCase(route.sessionId, edit = edit)
            .onSuccess { updated -> _state.update { it.copy(session = updated) } }
            .onFailure { messages.failure(it, Res.string.couldnt_save_changes) }
    }

    private fun editSteep(steepId: String, edit: (Steep) -> Steep) {
        viewModelScope.launch { saveSteep(steepId, edit) }
    }

    private suspend fun saveSteep(steepId: String, edit: (Steep) -> Steep) {
        editSteepUseCase(steepId, edit)
            .onSuccess { updated -> _state.update { it.copy(session = updated) } }
            .onFailure { messages.failure(it, Res.string.couldnt_save_changes) }
    }

    private fun toggleTag(tagId: String) {
        val id = _state.value.editingSteepId ?: return
        // Saved as shown, so a failed write or a sheet opened before one landed can't leave them apart
        val tags = _state.updateAndGet { it.copy(editTags = it.editTags.toggled(tagId)) }.editTags
        editSteep(id) { it.copy(tags = tags) }
    }

    /** Makes the tag and puts it on the steep being edited. */
    private fun createTag(name: String) {
        val steepId = _state.value.editingSteepId ?: return
        viewModelScope.launch {
            try {
                val tag = tastingTagRepository.createCustom(name)
                _state.update { it.copy(vocabulary = it.vocabulary + tag) }
                // The sheet may have moved to another steep while the tag was made
                if (_state.value.editingSteepId == steepId) {
                    toggleTag(tag.id)
                } else {
                    editSteep(steepId) { it.copy(tags = it.tags.toggled(tag.id)) }
                }
            } catch (e: Exception) {
                messages.failure(e, Res.string.couldnt_create_tag)
            }
        }
    }

    private fun openSteep(steepId: String) {
        val steep = _state.value.session?.steeps?.firstOrNull { it.id == steepId } ?: return
        _state.update {
            it.copy(
                editingSteepId = steepId,
                editRating = steep.rating ?: 0f,
                editNotes = steep.notes ?: "",
                editTags = steep.tags,
            )
        }
    }

    private fun addPhoto(imageBytes: ByteArray) {
        viewModelScope.launch {
            try {
                val path =
                    imageStorage.saveImage(imageBytes, "${Uuid.random()}.jpg", "session_images")
                editSteep(firstSteepId()) { it.copy(photos = it.photos + path) }
            } catch (e: Exception) {
                messages.failure(e, Res.string.couldnt_save_photo)
            }
        }
    }

    private fun removePhoto(path: String) {
        editSteep(firstSteepId()) { it.copy(photos = it.photos - path) }
        viewModelScope.launch {
            try {
                imageStorage.deleteImage(path)
            } catch (_: Exception) {
            }
        }
    }
}

sealed interface SessionReviewNavEvent {
    data class NavigateToHome(val finishedSessionId: String) : SessionReviewNavEvent
}
