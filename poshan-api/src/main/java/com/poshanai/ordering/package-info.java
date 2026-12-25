/**
 * What customers have ordered (ADR 0014): subscriptions, their service weeks and every single promised meal. A week
 * goes from open over locked to paid; only meals of a paid week are cooked. Kitchens and delivery report back through
 * {@code MealProgressService} and never change an order themselves.
 */
package com.poshanai.ordering;
