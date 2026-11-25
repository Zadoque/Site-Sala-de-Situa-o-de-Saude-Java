package com.example.nss.user.entity;

public record AccessRequestCommand(
    String name, String email, String reason, String requestedRole) {}
