package com.poshanai.ordering.internal;

/**
 * Who an invoice is for.
 *
 * @param text name and address
 * @param region the state of the address; null where addresses have none
 */
record InvoiceAddress(String text, String region) {}
