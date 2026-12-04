package com.example.reliefops.requests;

import java.util.List;

public record ReliefRequestPage(List<ReliefRequestResponse> content, int page, int size,
                               long totalElements, int totalPages) { }
