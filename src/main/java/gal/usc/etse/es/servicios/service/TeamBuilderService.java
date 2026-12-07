package gal.usc.etse.es.servicios.service;

import gal.usc.etse.es.servicios.exceptions.InvalidInputException;
import gal.usc.etse.es.servicios.exceptions.MoveNotFoundException;
import gal.usc.etse.es.servicios.exceptions.PokemonNotFoundException;
import gal.usc.etse.es.servicios.exceptions.TeamNotFoundException;
import gal.usc.etse.es.servicios.model.dto.TeamRequest;
import gal.usc.etse.es.servicios.model.dto.TeamResponse;
import gal.usc.etse.es.servicios.model.entity.MovementData;
import gal.usc.etse.es.servicios.model.entity.PokemonData;
import gal.usc.etse.es.servicios.model.entity.PokemonInTeam;
import gal.usc.etse.es.servicios.model.entity.PokemonMovement;
import gal.usc.etse.es.servicios.model.entity.PokemonTeam;
import gal.usc.etse.es.servicios.repository.MovementDataRepository;
import gal.usc.etse.es.servicios.repository.PokemonDataRepository;
import gal.usc.etse.es.servicios.repository.PokemonTeamRepository;
import gal.usc.etse.es.servicios.utils.FormatUtils;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class TeamBuilderService {

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    private final PokemonTeamRepository teamRepository;
    private final PokemonDataRepository pokemonRepository;
    private final MovementDataRepository moveRepository;
    private final String baseSpriteUrl;
    private final String baseCryUrl;

    public TeamBuilderService(
            PokemonTeamRepository teamRepository,
            PokemonDataRepository pokemonRepository,
            MovementDataRepository moveRepository,
            @Value("${duelmon.app.base-url}") String baseUrl,
            @Value("${duelmon.sprites.base-url}") String spriteUrl,
            @Value("${duelmon.cries.base-url}") String cryUrl) {
        this.teamRepository = teamRepository;
        this.pokemonRepository = pokemonRepository;
        this.moveRepository = moveRepository;
        this.baseSpriteUrl = baseUrl + spriteUrl;
        this.baseCryUrl = baseUrl + cryUrl;
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> getTeams(UUID ownerId) {
        return teamRepository.findAllByOwnerIdOrderByCreatedAtAsc(ownerId).stream()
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
        List<PokemonInTeam> members = buildMembers(request.pokemon());
        PokemonTeam team = new PokemonTeam(ownerId, request.name(), members);
        team.validate();

        PokemonTeam saved = teamRepository.saveAndFlush(team);
        return TeamResponse.from(saved, baseSpriteUrl, baseCryUrl);
    }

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
            PokemonData species = (PokemonData) Hibernate.unproxy(member.getPokemonData());
            Hibernate.initialize(species.getLearnset());

            List<PokemonMovement> detachedMoves = new ArrayList<>();
            for (PokemonMovement pm : member.getPokemonMovements()) {
                MovementData move = (MovementData) Hibernate.unproxy(pm.getMovementData());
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
            PokemonData species = resolvePokemon(req.speciesId());
            List<PokemonMovement> moves = new ArrayList<>();
            for (String moveId : req.moves()) {
                moves.add(new PokemonMovement(resolveMove(moveId)));
            }
            members.add(new PokemonInTeam(species, moves));
        }
        return members;
    }

    private PokemonData resolvePokemon(String pokemonIdentifier) {
        if (pokemonIdentifier == null || pokemonIdentifier.isBlank()) {
            throw new InvalidInputException("La entrada del Pokémon no puede estar vacía");
        }

        String clean = pokemonIdentifier.trim();
        if (DIGITS.matcher(clean).matches()) {
            int number;
            try {
                number = Integer.parseInt(clean);
            } catch (NumberFormatException e) {
                throw new InvalidInputException("El número del Pokémon no es válido: " + clean);
            }
            return pokemonRepository.findWithLearnsetByNumber(number)
                    .orElseThrow(() -> new PokemonNotFoundException("Pokémon no encontrado con número: " + number));
        }

        String id = FormatUtils.toSlug(clean);
        if (id.isEmpty()) {
            throw new InvalidInputException("El identificador del Pokémon no es válido: '" + pokemonIdentifier + "'");
        }
        return pokemonRepository.findWithLearnsetById(id)
                .orElseThrow(() -> new PokemonNotFoundException("Pokémon no encontrado con ID: " + id));
    }

    private MovementData resolveMove(String moveId) {
        String id = FormatUtils.toSlug(moveId);
        if (id.isEmpty()) {
            throw new InvalidInputException("El ID del movimiento no puede estar vacío o no es válido");
        }
        return moveRepository.findById(id)
                .orElseThrow(() -> new MoveNotFoundException("Movimiento no encontrado con ID: " + id));
    }
}
