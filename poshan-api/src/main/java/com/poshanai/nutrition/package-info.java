/**
 * The nutrition engine: totals computed from grams and per-100 g macro values (calories are 4 x protein + 4 x carbohydrate + 9 x fat). It depends on nothing
 * (no database, no other module), so a total can never come from anywhere else, least of all from an LLM.
 */
package com.poshanai.nutrition;
