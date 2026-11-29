package it.f24q;

/** Voce di catalogo immutabile, condivisa da SDK e CLI. */
public record FormatSpec(String id, String version, String state, String externalCheck,
                         String directions, String limitations, int maxBytes) {}
