package com.game.chess.Controller;

import com.game.chess.DTO.MoveRequest;
import com.game.chess.DTO.MoveResponse;
import com.game.chess.Model.User;
import com.game.chess.Service.MoveService;
import com.game.chess.Service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/moves")
@RequiredArgsConstructor
public class MoveController {

    private final MoveService moveService;
    private final UserService userService;

    @PostMapping("")
    public ResponseEntity<?> createMove(@Valid @RequestBody MoveRequest request, Principal principal) {
        if(principal == null){
            throw new AccessDeniedException("Unauthorized action");
        }
        // Extract the verified username from the JWT token's subject
        String username = principal.getName();
        // Resolve the authoritative user ID from the database using the secure username
        User currentUser = userService.findByUsername(username);
        try {
            MoveResponse response = moveService.createMove(currentUser.getId(), request);
            return new ResponseEntity<>(response, HttpStatus.CREATED);
        } catch (DataIntegrityViolationException e) {

            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body("Move number conflict — please retry.");
        }
    }

    @GetMapping("/game/{gameId}")
    public ResponseEntity<List<MoveResponse>> getMovesForGame(@PathVariable Long gameId, Principal principal) {
        User currentUser = userService.findByUsername(principal.getName());
        boolean admin = currentUser.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        List<MoveResponse> moves = moveService.getMovesForGame(gameId, currentUser.getId(), admin);
        return ResponseEntity.ok(moves);
    }
}
