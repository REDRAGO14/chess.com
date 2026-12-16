package com.game.chess.Controller;

import com.game.chess.DTO.GameResponse;
import com.game.chess.Model.User;
import com.game.chess.Service.GameService;
import com.game.chess.Service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;
    private final UserService userService;

    private Long authenticatedUserId(User principal) {
        return userService.findByUsername(principal.getUsername()).getId();
    }


    @PostMapping
    public ResponseEntity<GameResponse> createGame(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(gameService.createGame(authenticatedUserId(currentUser)));
    }


    @PostMapping("/{id}/join")
    public ResponseEntity<GameResponse> joinGame(@PathVariable Long id, @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(gameService.joinGame(id, authenticatedUserId(currentUser)));
    }


    @PostMapping("/{id}/start")
    public ResponseEntity<GameResponse> startGame(@PathVariable Long id, @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(gameService.startGame(id, authenticatedUserId(currentUser)));
    }


    @PostMapping("/{id}/resign")
    public ResponseEntity<GameResponse> resignGame(@PathVariable Long id, @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(gameService.resignGame(id, authenticatedUserId(currentUser)));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<GameResponse> cancelGame(@PathVariable Long id, @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(gameService.cancelGame(id, authenticatedUserId(currentUser)));
    }


    @GetMapping("/{id}")
    public ResponseEntity<GameResponse> getGame(@PathVariable Long id, @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(gameService.getGame(id, authenticatedUserId(currentUser)));
    }
}
