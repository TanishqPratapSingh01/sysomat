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
package de.hawhhamburg.sysomat.lang.sysc;

import java.util.Objects;

/**
 * A SysC type reference (AGENTS.md section 5, stage 1): {@code void},
 * {@code char}, {@code int}, pointers to those and one-dimensional
 * arrays. There are no structs, no unsigned types and no floats.
 *
 * <p>An array is a type with a non-negative {@link #getArraySize()};
 * a pointer is a {@link Kind#POINTER} type with an element type. Both
 * are only legal in declarations, {@code void} only as a function
 * return type.</p>
 */
public final class SyscType {

    /** The base kinds of the type system. */
    public enum Kind {
        /** The empty type, only as function return type. */
        VOID,
        /** One byte, values 0 to 255. */
        CHAR,
        /** Four bytes, signed. */
        INT,
        /** A pointer to {@link #getElementType()}. */
        POINTER
    }

    private final Kind kind;
    private final SyscType elementType;
    private final int arraySize;

    private SyscType(Kind kind, SyscType elementType, int arraySize) {
        this.kind = kind;
        this.elementType = elementType;
        this.arraySize = arraySize;
    }

    /** A {@code void}, {@code char} or {@code int} type. */
    public static SyscType of(Kind kind) {
        if (kind == Kind.POINTER) {
            throw new IllegalArgumentException("pointer type needs an element type");
        }
        return new SyscType(kind, null, -1);
    }

    /** A pointer to {@code elementType}. */
    public static SyscType pointerTo(SyscType elementType) {
        return new SyscType(Kind.POINTER, elementType, -1);
    }

    /** A copy of {@code base} with an array size. */
    public SyscType arrayOf(int size) {
        if (size < 0) {
            throw new IllegalArgumentException("array size must not be negative");
        }
        return new SyscType(kind, elementType, size);
    }

    public Kind getKind() {
        return kind;
    }

    /**
     * The pointed-to type of a pointer, or {@code null} for the base
     * kinds.
     */
    public SyscType getElementType() {
        return elementType;
    }

    /**
     * The array size, or {@code -1} if this is not an array type.
     */
    public int getArraySize() {
        return arraySize;
    }

    public boolean isArray() {
        return arraySize >= 0;
    }

    /**
     * The type of the elements of an array. For a non-array this is
     * the type itself.
     */
    public SyscType arrayElement() {
        if (!isArray()) {
            return this;
        }
        if (kind == Kind.POINTER) {
            return new SyscType(Kind.POINTER, elementType, -1);
        }
        return of(kind);
    }

    /**
     * The type an array expression decays to: a pointer to its first
     * element. For a non-array this is the type itself.
     */
    public SyscType decayed() {
        if (!isArray()) {
            return this;
        }
        return pointerTo(arrayElement());
    }

    /** The size in bytes of one value of this type. */
    public int byteSize() {
        switch (kind) {
            case CHAR:
                return 1;
            case INT:
            case POINTER:
                return 4;
            case VOID:
            default:
                return 0;
        }
    }

    /** A human-readable type name, for example {@code char*} or {@code int[10]}. */
    public String describe() {
        if (isArray()) {
            return baseDescribe() + "[" + arraySize + "]";
        }
        return baseDescribe();
    }

    private String baseDescribe() {
        switch (kind) {
            case VOID:
                return "void";
            case CHAR:
                return "char";
            case INT:
                return "int";
            case POINTER:
            default:
                return elementType.baseDescribe() + "*";
        }
    }

    @Override
    public String toString() {
        return describe();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SyscType)) {
            return false;
        }
        SyscType that = (SyscType) other;
        return kind == that.kind
                && arraySize == that.arraySize
                && Objects.equals(elementType, that.elementType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, elementType, arraySize);
    }
}