/**
 * Money (ADR 0014): what customers are charged, what they get back, and the papers for both. Knows nothing about
 * meals: whoever owes or gets money is named by a reference. Every call to the payment provider carries a key, so
 * repeating it after a crash never moves money twice.
 */
package com.poshanai.payment;
