package br.com.devops.importation;

import java.util.List;

public record DocumentExtraction(String mediaType, String method, String warning, List<ImportItem> items) {}
