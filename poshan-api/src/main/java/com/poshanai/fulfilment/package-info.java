/**
 * From a paid meal to the door (ADR 0014): what kitchens can cook, who is asked to cook what, packing, boxes, delivery
 * runs, and the queue of everything that needs an operator. Orders are changed only through
 * {@code ordering.MealProgressService}. Order of locks everywhere: kitchen setup, batches, boxes, meals.
 */
package com.poshanai.fulfilment;
