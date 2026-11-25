package com.example.nss.user.entity;

import java.util.List;

public record AccessRequestPage(
    List<AccessRequestStatus> items, int page, int size, long totalElements) {}
