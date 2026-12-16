package com.game.chess.Service;

import com.game.chess.DTO.MoveRequest;
import com.game.chess.DTO.MoveResponse;
import com.game.chess.Exception.GameNotFoundException;
import com.game.chess.Exception.InvalidGameStateException;
import com.game.chess.Exception.InvalidMoveException;
import com.game.chess.Exception.NotAGameParticipantException;
import com.game.chess.Exception.NotYourTurnException;
import com.game.chess.Exception.UserNotFound;
import com.game.chess.Model.Game;
import com.game.chess.Model.GameStatus;
import com.game.chess.Model.GameMove;
import com.game.chess.Model.User;
import com.game.chess.Repository.GameRepository;
import com.game.chess.Repository.MoveRepository;
import com.game.chess.Repository.UserRepository;
import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Rank;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MoveService {

    private final MoveRepository moveRepository;
    private final UserRepository userRepository;
    private final GameRepository gameRepository;
    private final MoveHistoryService moveHistoryService;
    private final MatchEscrowService matchEscrowService;

    @Transactional(noRollbackFor = InvalidMoveException.class)
    public MoveResponse createMove(Long userId, MoveRequest request) {

        Game game = gameRepository.findByIdForUpdate(request.getGameId())
                .orElseThrow(() -> new GameNotFoundException("Game " + request.getGameId() + " not found"));

        User player = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("Player " + userId + " not found"));

        if (game.getStatus() != GameStatus.ACTIVE) {
            throw new InvalidGameStateException("Game is not active (status: " + game.getStatus() + ")");
        }

        boolean isWhite = game.getWhiteplayer().getId().equals(player.getId());
        boolean isBlack = game.getBlackplayer() != null && game.getBlackplayer().getId().equals(player.getId());
        if (!isWhite && !isBlack) {
            throw new NotAGameParticipantException("You are not a player in game " + game.getId());
        }

        // Check the running clock before validating the move. Do not persist the
        // deduction for an illegal move.
        LocalDateTime now = LocalDateTime.now();
        Long remainingAfterElapsed = null;
        boolean timedOutWhite = false;
        if (game.getLastMoveAt() != null) {
            long elapsedSeconds = Duration.between(game.getLastMoveAt(), now).getSeconds();

            if (whiteToMoveCheck(game)) {
                long newTime = game.getWhiteTimeRemaining() - elapsedSeconds;
                if (newTime <= 0) {
                    game.setWhiteTimeRemaining(0L);
                    game.setStatus(GameStatus.FINISHED);
                    gameRepository.save(game);
                    matchEscrowService.settleCompletedGame(game.getId(), game.getBlackplayer().getId());
                    throw new InvalidMoveException("White ran out of time! Black wins.");
                }
                remainingAfterElapsed = newTime;
                timedOutWhite = true;
            } else {
                long newTime = game.getBlackTimeRemaining() - elapsedSeconds;
                if (newTime <= 0) {
                    game.setBlackTimeRemaining(0L);
                    game.setStatus(GameStatus.FINISHED);
                    gameRepository.save(game);
                    matchEscrowService.settleCompletedGame(game.getId(), game.getWhiteplayer().getId());
                    throw new InvalidMoveException("Black ran out of time! White wins.");
                }
                remainingAfterElapsed = newTime;
            }
        }

        Board board = new Board();
        board.loadFromFen(game.getFen());

        boolean whiteToMove = board.getSideToMove() == Side.WHITE;
        if (whiteToMove != isWhite) {
            throw new NotYourTurnException("It is not your turn");
        }

        Square from = parseSquare(request.getFromSquare());
        Square to = parseSquare(request.getToSquare());
        Piece piece = board.getPiece(from);
        if (piece == Piece.NONE) {
            throw new InvalidMoveException("There is no piece on " + from);
        }

        com.github.bhlangonijr.chesslib.move.Move chessMove = buildChessMove(piece, from, to, request.getPromotion());
        if (!board.isMoveLegal(chessMove, true)) {
            throw new InvalidMoveException("Illegal move: " + from + " to " + to);
        }

        if (remainingAfterElapsed != null) {
            if (timedOutWhite) game.setWhiteTimeRemaining(remainingAfterElapsed);
            else game.setBlackTimeRemaining(remainingAfterElapsed);
        }

        String sanNotation = moveHistoryService.toSan(game.getFen(), chessMove);
        Piece captured = board.getPiece(to);
        boolean pawnChangedFile = piece.getPieceType() == PieceType.PAWN && from.getFile() != to.getFile();
        if (captured == Piece.NONE && pawnChangedFile) {
            captured = piece.getPieceSide() == Side.WHITE ? Piece.BLACK_PAWN : Piece.WHITE_PAWN;
        }

        board.doMove(chessMove);
        game.setFen(board.getFen());

        boolean checkmated = board.isMated();
        boolean drawn = board.isDraw() || board.isStaleMate();
        if (checkmated || drawn) {
            game.setStatus(GameStatus.FINISHED);
            Long winnerId = drawn ? null : (board.getSideToMove() == Side.WHITE
                    ? game.getBlackplayer().getId() : game.getWhiteplayer().getId());
            matchEscrowService.settleCompletedGame(game.getId(), winnerId);
        }

        game.setLastMoveAt(now);

        GameMove move = new GameMove();
        move.setGame(game);
        move.setPlayer(player);
        move.setMoveNumber(moveRepository.countByGameId(game.getId()) + 1);
        move.setFromSquare(request.getFromSquare());
        move.setToSquare(request.getToSquare());
        move.setSan(sanNotation);
        move.setPieceMoved(piece.name());
        move.setCapturedPiece(captured == Piece.NONE ? null : captured.name());

        gameRepository.save(game);
        GameMove saved = moveRepository.save(move);
        return toResponse(saved);
    }

    private boolean whiteToMoveCheck(Game game) {
        Board tempBoard = new Board();
        tempBoard.loadFromFen(game.getFen());
        return tempBoard.getSideToMove() == Side.WHITE;
    }

    private List<MoveResponse> loadMovesForGame(Long gameId) {
        return moveRepository.findByGameIdOrderByMoveNumberAsc(gameId)
                .stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MoveResponse> getMovesForGame(Long gameId, Long userId, boolean admin) {
        if (admin) {
            return loadMovesForGame(gameId);
        }
        Game game = gameRepository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException("Game " + gameId + " not found"));
        boolean participant = game.getWhiteplayer().getId().equals(userId)
                || (game.getBlackplayer() != null && game.getBlackplayer().getId().equals(userId));
        if (!participant) {
            throw new NotAGameParticipantException("You are not a player in game " + gameId);
        }
        return loadMovesForGame(gameId);
    }

    private Square parseSquare(String text) {
        try {
            return Square.valueOf(text.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new InvalidMoveException("Invalid square: " + text);
        }
    }

    private com.github.bhlangonijr.chesslib.move.Move buildChessMove(Piece piece, Square from, Square to, String promotion) {
        boolean white = piece.getPieceSide() == Side.WHITE;
        boolean isPawn = piece.getPieceType() == PieceType.PAWN;
        boolean lastRank = (white && to.getRank() == Rank.RANK_8) || (!white && to.getRank() == Rank.RANK_1);

        if (isPawn && lastRank) {
            String choice = promotion == null ? "Q" : promotion.toUpperCase();
            Piece promoted;
            switch (choice) {
                case "R" -> promoted = white ? Piece.WHITE_ROOK : Piece.BLACK_ROOK;
                case "B" -> promoted = white ? Piece.WHITE_BISHOP : Piece.BLACK_BISHOP;
                case "N" -> promoted = white ? Piece.WHITE_KNIGHT : Piece.BLACK_KNIGHT;
                default -> promoted = white ? Piece.WHITE_QUEEN : Piece.BLACK_QUEEN;
            }
            return new com.github.bhlangonijr.chesslib.move.Move(from, to, promoted);
        }
        return new com.github.bhlangonijr.chesslib.move.Move(from, to);
    }

    private MoveResponse toResponse(GameMove move) {
        return new MoveResponse(
                move.getId(),
                move.getGame().getId(),
                move.getPlayer().getId(),
                move.getPlayer().getUserName(),
                move.getMoveNumber(),
                move.getFromSquare(),
                move.getToSquare(),
                move.getSan(),
                move.getPieceMoved(),
                move.getCapturedPiece(),
                move.getCreatedAt()
        );
    }
}
