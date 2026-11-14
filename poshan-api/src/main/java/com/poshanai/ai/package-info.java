/**
 * The AI that chooses recipes for a week. It sees only what it is handed (recipe ids, names, cuisines, times, diet
 * tags and the days and slots to fill), never who the person is, and it answers with recipe ids that the caller
 * validates. It never computes nutrition and never depends on the nutrition module (ADR 0002).
 */
package com.poshanai.ai;
