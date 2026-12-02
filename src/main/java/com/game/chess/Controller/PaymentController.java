package com.game.chess.Controller;

import com.game.chess.DTO.DepositRequest;
import com.game.chess.DTO.PaymentInitResponse;
import com.game.chess.DTO.PaymentStatusResponse;
import com.game.chess.Model.User;
import com.game.chess.Service.ChapaPaymentService;
import com.game.chess.Service.LinksVerificationService;
import com.game.chess.Service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {


    private final ChapaPaymentService chapaService;
    private final LinksVerificationService linksVerificationService;
    private final UserService userService;


// CHAPA: INITIALIZE DEPOSIT

    @PostMapping("/deposit")
    public ResponseEntity<PaymentInitResponse> deposit(
            @AuthenticationPrincipal User principal,
            @Valid @RequestBody DepositRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chapaService.initializePayment(
                        userService.findByUsername(principal.getUsername()).getId(),
                        request.getAmount()
                ));
    }


// CHAPA: VERIFY PAYMENT


    @GetMapping("/verify/{txRef}")
    public ResponseEntity<PaymentStatusResponse> verify(
            @AuthenticationPrincipal User principal,
            @PathVariable String txRef) {

        return ResponseEntity.ok(
                chapaService.confirmPayment(txRef, userService.findByUsername(principal.getUsername()).getId())
        );
    }


// LINKS.ET: VERIFY RECEIPT IMAGE

    @PostMapping(
            value = "/links/verify-receipt",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<Map<String, Object>> verifyLinksReceipt(
            @RequestParam("receipt") MultipartFile receipt)
            throws IOException {

        if (receipt == null || receipt.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Map<String, Object> result =
                linksVerificationService.verifyImage(receipt.getBytes());

        return ResponseEntity.ok(result);
    }


}
