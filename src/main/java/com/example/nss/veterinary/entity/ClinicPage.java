package com.example.nss.veterinary.entity;

import java.util.List;

public record ClinicPage(List<ClinicView> items, int page, int size, long totalElements) {}
