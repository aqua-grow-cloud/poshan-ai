package com.poshanai.market;

/**
 * One legal text of a country. It is plain text: every line is a paragraph, "# " begins a heading and "- " a point of a
 * list.
 *
 * @param version names the country and the wording, for example IN-2027-03; this is what is stored when somebody agrees
 * @param draft whether a lawyer still has to replace it
 */
public record LegalText(String version, boolean draft, String text) {}
