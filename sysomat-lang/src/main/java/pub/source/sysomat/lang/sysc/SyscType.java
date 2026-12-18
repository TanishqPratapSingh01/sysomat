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
package pub.source.sysomat.lang.sysc;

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
        /** A pointer; the pointed-to type is {@link SyscType#getElementType()}. */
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

    /**
     * A {@code void}, {@code char} or {@code int} type.
     *
     * @param kind the base kind, not {@link Kind#POINTER}
     * @return the type for the given base kind
     * @throws IllegalArgumentException if {@code kind} is
     *         {@link Kind#POINTER}; pointer types are created with
     *         {@link #pointerTo(SyscType)}
     */
    public static SyscType of(Kind kind) {
        if (kind == Kind.POINTER) {
            throw new IllegalArgumentException("pointer type needs an element type");
        }
        return new SyscType(kind, null, -1);
    }

    /**
     * A pointer to {@code elementType}.
     *
     * @param elementType the pointed-to type, not {@code null}
     * @return a pointer type with the given element type
     */
    public static SyscType pointerTo(SyscType elementType) {
        return new SyscType(Kind.POINTER, elementType, -1);
    }

    /**
     * A copy of this type with an array size; kind and element type
     * stay the same.
     *
     * @param size the number of elements, must not be negative
     * @return an array type based on this type
     * @throws IllegalArgumentException if {@code size} is negative
     */
    public SyscType arrayOf(int size) {
        if (size < 0) {
            throw new IllegalArgumentException("array size must not be negative");
        }
        return new SyscType(kind, elementType, size);
    }

    /**
     * The base kind of this type. An array type reports the kind of
     * its elements.
     *
     * @return the kind of this type
     */
    public Kind getKind() {
        return kind;
    }

    /**
     * The pointed-to type of a pointer, or {@code null} for the base
     * kinds.
     *
     * @return the element type of a pointer type, or {@code null}
     */
    public SyscType getElementType() {
        return elementType;
    }

    /**
     * The array size, or {@code -1} if this is not an array type.
     *
     * @return the number of elements, or {@code -1} for non-arrays
     */
    public int getArraySize() {
        return arraySize;
    }

    /**
     * Whether this is an array type.
     *
     * @return {@code true} when an array size was set
     */
    public boolean isArray() {
        return arraySize >= 0;
    }

    /**
     * The type of the elements of an array. For a non-array this is
     * the type itself.
     *
     * @return the element type of an array, this type otherwise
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
     *
     * @return a pointer to the first element for arrays, this type
     *         otherwise
     */
    public SyscType decayed() {
        if (!isArray()) {
            return this;
        }
        return pointerTo(arrayElement());
    }

    /**
     * The size in bytes of one value of this type.
     *
     * @return 1 for {@code char}, 4 for {@code int} and pointers,
     *         0 for {@code void}
     */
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

    /**
     * A human-readable type name, for example {@code char*} or
     * {@code int[10]}.
     *
     * @return the type name
     */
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

    /**
     * The human-readable type name; same as {@link #describe()}.
     *
     * @return the type name
     */
    @Override
    public String toString() {
        return describe();
    }

    /**
     * Two types are equal when kind, array size and element type
     * (recursively) are equal.
     *
     * @param other the object to compare with
     * @return {@code true} when {@code other} is a {@code SyscType}
     *         equal to this one
     */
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

    /**
     * A hash code consistent with {@link #equals(Object)}.
     *
     * @return the hash code of this type
     */
    @Override
    public int hashCode() {
        return Objects.hash(kind, elementType, arraySize);
    }
}
