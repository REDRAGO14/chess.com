package com.game.chess.Service;


import com.game.chess.Config.ChessConstants;
import com.game.chess.DTO.GameResponse;
import com.game.chess.Exception.GameNotFoundException;
import com.game.chess.Exception.InvalidGameStateException;
import com.game.chess.Exception.NotAGameParticipantException;
import com.game.chess.Exception.UserNotFound;
import com.game.chess.Model.Game;
import com.game.chess.Model.GameStatus;
import com.game.chess.Model.User;
import com.game.chess.Repository.GameRepository;
import com.game.chess.Repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.LocalDateTime;


@Service
@RequiredArgsConstructor
public class GameService {

    private final GameRepository gameRepository;
    private final UserRepository userRepository;
    private final MatchEscrowService matchEscrowService;
@Transactional
    public GameResponse createGame(Long userId) {
        User creator = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFound("User " + userId + " not found"));
    // Check if the user is already in a WAITING or ACTIVE game
    boolean isInGame = gameRepository.existsActiveGameForUser(
            creator.getId(),
            List.of(GameStatus.WAITING, GameStatus.READY,GameStatus.ACTIVE)
    );

    if (isInGame) {
        throw new InvalidGameStateException("User is already in an active or waiting game.");
    }
        Game game = new Game();
        game.setWhiteplayer(creator);
        game.setStatus(GameStatus.WAITING);
        game.setFen(ChessConstants.STRING_FEN);

        return GameResponse.from(gameRepository.save(game));
    }

    @Transactional
    public GameResponse joinGame(Long gameId, Long userId) {
        Game game = findGameForUpdateOrThrow(gameId);

        if (game.getStatus() != GameStatus.WAITING) {
            throw new InvalidGameStateException(
                    "Game " + gameId + " is not open for joining (status: " + game.getStatus() + ")");
        }


        if (game.getWhiteplayer().getId().equals(userId)) {
            throw new InvalidGameStateException("You are already in this game");
        }

        User joiner = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserNotFound("User " + userId + " not found"));
        // Check if the user is already in a WAITING or ACTIVE game
        boolean isInGame = gameRepository.existsActiveGameForUser(
                joiner.getId(),
                List.of(GameStatus.WAITING, GameStatus.READY, GameStatus.ACTIVE)
        );

        if (isInGame) {
            throw new InvalidGameStateException("User is already in an active or waiting game.");
        }
        game.setBlackplayer(joiner);
        game.setStatus(GameStatus.READY);

        return GameResponse.from(gameRepository.save(game));
    }

    @Transactional
    public GameResponse startGame(Long gameId, Long userId) {
        Game game = findGameForUpdateOrThrow(gameId);


        if (!isParticipant(game, userId)) {
            throw new NotAGameParticipantException("You are not a player in game " + gameId);
        }


        if (game.getStatus() == GameStatus.WAITING) {
            throw new InvalidGameStateException("Cannot start: two players are required");
        }
        if (game.getStatus() != GameStatus.READY) {
            throw new InvalidGameStateException(
                    "Game already started (status: " + game.getStatus() + ")");
        }

        game.setStatus(GameStatus.ACTIVE);
        game.setLastMoveAt(LocalDateTime.now());
        return GameResponse.from(gameRepository.save(game));
    }


    @Transactional
    public GameResponse resignGame(Long gameId, Long userId) {
        Game game = findGameForUpdateOrThrow(gameId);

        if (!isParticipant(game, userId)) {
            throw new NotAGameParticipantException("You are not a player in game " + gameId);
        }
        if (game.getStatus() != GameStatus.ACTIVE) {
            throw new InvalidGameStateException(
                    "Only an ACTIVE game can be resigned (status: " + game.getStatus() + ")");
        }

        game.setStatus(GameStatus.FINISHED);
        Long winnerId = game.getWhiteplayer().getId().equals(userId)
                ? game.getBlackplayer().getId() : game.getWhiteplayer().getId();
        matchEscrowService.settleCompletedGame(gameId, winnerId);
        return GameResponse.from(gameRepository.save(game));
    }

    @Transactional
    public GameResponse cancelGame(Long gameId, Long userId) {
        Game game = findGameForUpdateOrThrow(gameId);
        if (!isParticipant(game, userId)) {
            throw new NotAGameParticipantException("You are not a player in game " + gameId);
        }
        if (game.getStatus() != GameStatus.WAITING && game.getStatus() != GameStatus.READY) {
            throw new InvalidGameStateException("Only a waiting or ready game can be cancelled");
        }
        game.setStatus(GameStatus.FINISHED);
        matchEscrowService.settleCompletedGame(gameId, null);
        return GameResponse.from(gameRepository.save(game));
    }


    @Transactional(readOnly = true)
    public GameResponse getGame(Long gameId, Long userId) {
        Game game = findGameOrThrow(gameId);
        if (!isParticipant(game, userId)) {
            throw new NotAGameParticipantException("You are not a player in game " + gameId);
        }
        return GameResponse.from(game);
    }



    private Game findGameOrThrow(Long gameId) {
        return gameRepository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException("Game " + gameId + " not found"));
    }

    private Game findGameForUpdateOrThrow(Long gameId) {
        return gameRepository.findByIdForUpdate(gameId)
                .orElseThrow(() -> new GameNotFoundException("Game " + gameId + " not found"));
    }

    private User findUserOrThrow(Long userId) {

        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User " + userId + " not found"));
    }


    private boolean isParticipant(Game game, Long userId) {
        boolean isWhite = game.getWhiteplayer().getId().equals(userId);
        boolean isBlack = game.getBlackplayer() != null && game.getBlackplayer().getId().equals(userId);
        return isWhite || isBlack;
    }
}
