package com.example.nss.user.entity;

import java.util.List;

public record AccessDecisionCommand(String decision, String reason, List<String> targetRoles) {}
