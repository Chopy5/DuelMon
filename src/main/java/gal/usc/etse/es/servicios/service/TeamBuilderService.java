package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.*;
import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.model.entity.*;
import gal.usc.etse.es.servicios.repository.MoveRepository;
import gal.usc.etse.es.servicios.repository.PokemonTeamRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class TeamBuilderService {

    private static final int MAX_TEAMS = 30;

    private final PokemonTeamRepository teamRepository;
    private final MoveRepository moveRepository;
    private final String baseSpriteUrl;
    private final String baseCryUrl;
    private final SpeciesService speciesService;

    public TeamBuilderService(
            PokemonTeamRepository teamRepository,
            MoveRepository moveRepository,
            @Value("${duelmon.app.base-url}") String baseUrl,
            @Value("${duelmon.sprites.base-url}") String spriteUrl,
            @Value("${duelmon.cries.base-url}") String cryUrl,
            SpeciesService speciesService) {
        this.teamRepository = teamRepository;
        this.moveRepository = moveRepository;
        this.baseSpriteUrl = baseUrl + spriteUrl;
        this.baseCryUrl = baseUrl + cryUrl;
        this.speciesService = speciesService;
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> getTeams(UUID ownerId) {
        return teamRepository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map(team -> TeamResponse.from(team, baseSpriteUrl, baseCryUrl))
                .toList();
    }

    @Transactional(readOnly = true)
    public TeamResponse getTeam(UUID ownerId, UUID teamId) {
        PokemonTeam team = teamRepository.findByIdAndOwnerId(teamId, ownerId)
                .orElseThrow(() -> new TeamNotFoundException(teamId));
        return TeamResponse.from(team, baseSpriteUrl, baseCryUrl);
    }

    @Transactional
    public TeamResponse createTeam(UUID ownerId, TeamRequest request) {


        if (teamRepository.countByOwnerId(ownerId) >= MAX_TEAMS) {
            throw new InvalidInputException("Has alcanzado el máximo de " + MAX_TEAMS + " equipos, borra uno");
        }

        List<PokemonInTeam> members = buildMembers(request.pokemon());
        PokemonTeam team = new PokemonTeam(ownerId, request.name(), members);
        team.validate();

        PokemonTeam saved = teamRepository.saveAndFlush(team);
        return TeamResponse.from(saved, baseSpriteUrl, baseCryUrl);
    }

    // Si hay choque entre versiones reintentos
    @Retryable(
            maxRetries = 3,
            delay = 100,
            multiplier = 2.0,
            maxDelay = 500,
            jitter = 20,
            includes = ObjectOptimisticLockingFailureException.class
    )
    @Transactional
    public TeamResponse updateTeam(UUID ownerId, UUID teamId, TeamRequest request) {
        PokemonTeam team = teamRepository.findByIdAndOwnerId(teamId, ownerId)
                .orElseThrow(() -> new TeamNotFoundException(teamId));

        List<PokemonInTeam> members = buildMembers(request.pokemon());
        // Validamos antes de mutar la entidad gestionada para evitar cambios sucios si falla
        new PokemonTeam(ownerId, request.name(), members).validate();

        team.update(request.name(), members);
        PokemonTeam saved = teamRepository.saveAndFlush(team);
        return TeamResponse.from(saved, baseSpriteUrl, baseCryUrl);
    }

    @Transactional
    public void deleteTeam(UUID ownerId, UUID teamId) {
        PokemonTeam team = teamRepository.findByIdAndOwnerId(teamId, ownerId)
                .orElseThrow(() -> new TeamNotFoundException(teamId));
        teamRepository.delete(team);
    }

    // Devuelve una copia validada y desacoplada de Hibernate, lista para BattleService / BattleSession.
    @Transactional(readOnly = true)
    public PokemonTeam getTeamForBattle(UUID ownerId, UUID teamId) {
        PokemonTeam stored = teamRepository.findByIdAndOwnerId(teamId, ownerId)
                .orElseThrow(() -> new TeamNotFoundException(teamId));

        List<PokemonInTeam> detachedMembers = new ArrayList<>();
        for (PokemonInTeam member : stored.getPokemonList()) {
            Species species = (Species) Hibernate.unproxy(member.getPokemonData());
            Hibernate.initialize(species.getLearnset());

            List<PokemonMovement> detachedMoves = new ArrayList<>();
            for (PokemonMovement pm : member.getPokemonMovements()) {
                Move move = (Move) Hibernate.unproxy(pm.getMovementData());
                detachedMoves.add(new PokemonMovement(move));
            }
            detachedMembers.add(new PokemonInTeam(species, detachedMoves));
        }

        PokemonTeam readyTeam = new PokemonTeam(stored.getOwnerId(), stored.getName(), detachedMembers);
        readyTeam.validate();
        return readyTeam;
    }

    private List<PokemonInTeam> buildMembers(List<TeamRequest.TeamPokemonRequest> requests) {
        List<PokemonInTeam> members = new ArrayList<>();
        for (TeamRequest.TeamPokemonRequest req : requests) {
            Species species = resolvePokemon(req.speciesId());
            List<PokemonMovement> moves = new ArrayList<>();
            for (String moveId : req.moves()) {
                moves.add(new PokemonMovement(resolveMove(moveId)));
            }
            members.add(new PokemonInTeam(species, moves));
        }
        return members;
    }

    private Species resolvePokemon(String pokemonIdentifier) {
        if (pokemonIdentifier == null || pokemonIdentifier.isBlank()) {
            throw new InvalidInputException("La entrada del Pokémon no puede estar vacía");
        }
        return speciesService.dispatchPokemon(pokemonIdentifier);
    }

    private Move resolveMove(String moveId) {
        String id = FormatUtils.toSlug(moveId);
        if (id.isEmpty()) {
            throw new InvalidInputException("El ID del movimiento no puede estar vacío o no es válido");
        }
        return moveRepository.findById(id)
                .orElseThrow(() -> new MoveNotFoundException("Movimiento no encontrado con ID: " + id));
    }

    // Borra todos los equipos del ususario
    @Transactional
    public void removeAllOf(UUID ownerId) {
        teamRepository.deleteAllByOwnerId(ownerId);
    }
}
