package com.recallbox.controller;

import com.recallbox.dto.UserResponse;
import com.recallbox.security.CurrentUser;
import com.recallbox.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users")
public class UserController {

    private final UserService users;

    public UserController(UserService users) { this.users = users; }

    @Operation(summary = "Get the current user")
    @GetMapping("/me")
    public UserResponse me() {
        return UserResponse.from(users.getActive(CurrentUser.id()));
    }

    @Operation(summary = "Request account deletion (202: data is purged asynchronously)")
    @DeleteMapping("/me")
    public ResponseEntity<Void> delete() {
        users.requestDeletion(CurrentUser.id());
        return ResponseEntity.accepted().build();
    }
}
