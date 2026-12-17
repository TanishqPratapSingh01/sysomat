/*
 * This file is part of Sys-O-Mat.
 *
 * Sys-O-Mat is free software: you can redistribute it and/or modify it
 * under the terms of the European Union Public Licence (EUPL) v1.2.
 * You may obtain a copy of the Licence at
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * SPDX-License-Identifier: EUPL-1.2
 */
package de.hawhhamburg.sysomat.machine.cpu;

/**
 * The registers that can appear in a {@link RegisterWriteEvent}.
 */
public enum RegisterId {
    /** eax. */
    EAX,
    /** ebx. */
    EBX,
    /** ecx. */
    ECX,
    /** edx. */
    EDX,
    /** ebp. */
    EBP,
    /** esp. */
    ESP,
    /** eip. */
    EIP,
    /** eflags. */
    EFLAGS,
    /** cr0. */
    CR0,
    /** cr2. */
    CR2,
    /** cr3. */
    CR3,
    /** idtr. */
    IDTR,
    /** ksp, the kernel stack pointer. */
    KSP,
    /** the current privilege level. */
    CPL
}