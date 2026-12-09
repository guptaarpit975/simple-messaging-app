package com.example.messaging.service;

import com.example.messaging.dto.UserResponse;
import com.example.messaging.exception.ResourceNotFoundException;
import com.example.messaging.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(String username) {
        return userRepository.findByUsername(username)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listOtherUsers(String username) {
        return userRepository.findByUsernameNotOrderByDisplayNameAsc(username).stream()
                .map(UserResponse::from)
                .toList();
    }
}
