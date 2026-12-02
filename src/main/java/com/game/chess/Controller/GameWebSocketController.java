package com.game.chess.Controller;

import com.game.chess.DTO.MoveRequest;
import com.game.chess.DTO.MoveResponse;
import com.game.chess.Model.User;
import com.game.chess.Service.MoveService;
import com.game.chess.Service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class GameWebSocketController {

    private final MoveService moveService;
    private final UserService userService;
    private final SimpMessagingTemplate messagingTemplate;

    @MessageMapping("/game/{gameId}/move")
    public void makeMove(@DestinationVariable Long gameId, @Payload MoveRequest request, Principal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Unauthorized WebSocket action");
        }

        // Extract the verified username from the JWT token's subject
        String username = principal.getName();

        // Resolve the authoritative user ID from the database using the secure username
        User currentUser = userService.findByUsername(username);

        // Ensure the request DTO has the correct gameId from the route
        request.setGameId(gameId);

        // ✅ Pass the secure verified user ID directly into createMove
        MoveResponse response = moveService.createMove(currentUser.getId(), request);

        // Broadcast the move update to all clients subscribed to this game room
        messagingTemplate.convertAndSend("/topic/game/" + gameId, response);
    }
}
