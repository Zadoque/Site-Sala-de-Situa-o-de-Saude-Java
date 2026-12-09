package com.example.nss.institutional.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record TeamRequest(@NotNull @Valid List<@Valid TeamMemberRequest> team) {}
