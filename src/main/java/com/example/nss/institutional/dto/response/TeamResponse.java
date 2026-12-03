package com.example.nss.institutional.dto.response;

import java.util.List;

public record TeamResponse(List<TeamMemberResponse> team, int revision) {}
