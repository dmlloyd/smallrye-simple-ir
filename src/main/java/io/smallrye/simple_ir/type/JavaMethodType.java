package io.smallrye.simple_ir.type;

import static java.util.Objects.hash;

import java.lang.classfile.Attributes;
import java.lang.classfile.MethodModel;
import java.lang.classfile.MethodSignature;
import java.lang.classfile.attribute.SignatureAttribute;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import io.smallrye.common.constraint.Assert;

/// Represents a complete Java-level method signature and descriptor.
///
/// Contains the return type, formal parameter types, optional receiver type, declared exception types,
/// and generic type parameters.
///
/// {@code JavaMethodType} instances are immutable and thread-safe, and may be freely shared across threads.
public final class JavaMethodType {

    private final JavaType returnType;
    private final List<JavaType> parameterTypes;
    private final JavaType receiverType;
    private final List<JavaType> thrownTypes;
    private final List<JavaType.TypeVariable> typeParameters;

    private JavaMethodType(final JavaType returnType, final List<JavaType> parameterTypes, final JavaType receiverType,
            final List<JavaType> thrownTypes, final List<JavaType.TypeVariable> typeParameters) {
        this.returnType = Assert.checkNotNullParam("returnType", returnType);
        this.parameterTypes = List.copyOf(Assert.checkNotNullParam("parameterTypes", parameterTypes));
        this.receiverType = receiverType;
        this.thrownTypes = List.copyOf(Assert.checkNotNullParam("thrownTypes", thrownTypes));
        this.typeParameters = List.copyOf(Assert.checkNotNullParam("typeParameters", typeParameters));
    }

    /// Creates a [JavaMethodType] with the given return type and parameter types.
    ///
    /// @param returnType the method return type (must not be {@code null})
    /// @param parameterTypes the formal parameter types (must not be {@code null})
    /// @return the method type
    public static JavaMethodType of(final JavaType returnType, final List<JavaType> parameterTypes) {
        return new JavaMethodType(returnType, parameterTypes, null, List.of(), List.of());
    }

    /// Creates a [JavaMethodType] with the given return type and parameter types.
    ///
    /// @param returnType the method return type (must not be {@code null})
    /// @param parameterTypes the formal parameter types
    /// @return the method type
    public static JavaMethodType of(final JavaType returnType, final JavaType... parameterTypes) {
        return of(returnType, List.of(parameterTypes));
    }

    /// Creates a [JavaMethodType] from a bytecode [MethodTypeDesc].
    ///
    /// @param desc the method type descriptor (must not be {@code null})
    /// @return the method type
    public static JavaMethodType of(final MethodTypeDesc desc) {
        Assert.checkNotNullParam("desc", desc);
        final JavaType ret = JavaType.of(desc.returnType());
        final List<JavaType> params = desc.parameterList().stream().map(JavaType::of).toList();
        return of(ret, params);
    }

    /// Creates a [JavaMethodType] by reading the descriptor and optional generic signature of a method.
    ///
    /// @param method the method model (must not be {@code null})
    /// @return the method type
    public static JavaMethodType of(final MethodModel method) {
        Assert.checkNotNullParam("method", method);
        final Optional<SignatureAttribute> sigAttr = method.findAttribute(Attributes.signature());
        if (sigAttr.isPresent()) {
            final MethodSignature sig = sigAttr.get().asMethodSignature();
            final JavaType returnType = JavaType.fromSignature(sig.result());
            final List<JavaType> parameterTypes = sig.arguments().stream().map(JavaType::fromSignature).toList();
            final List<JavaType> thrownTypes = sig.throwableSignatures().stream().map(JavaType::fromSignature)
                    .toList();
            final List<JavaType.TypeVariable> typeParams = sig.typeParameters().stream()
                    .map(JavaType.TypeVariable::fromSignature)
                    .toList();
            return new JavaMethodType(returnType, parameterTypes, null, thrownTypes, typeParams);
        }
        return of(method.methodTypeSymbol());
    }

    /// {@return the return type of this method}
    public JavaType returnType() {
        return returnType;
    }

    /// {@return the list of formal parameter types}
    public List<JavaType> parameterTypes() {
        return parameterTypes;
    }

    /// {@return the parameter type at the given index}
    ///
    /// @param index the 0-based index
    public JavaType parameterType(final int index) {
        return parameterTypes.get(index);
    }

    /// {@return the number of formal parameters}
    public int parameterCount() {
        return parameterTypes.size();
    }

    /// {@return the explicit receiver type, or {@code null} if none}
    public JavaType receiverType() {
        return receiverType;
    }

    /// {@return the list of declared thrown exception types}
    public List<JavaType> thrownTypes() {
        return thrownTypes;
    }

    /// {@return the list of generic type parameters}
    public List<JavaType.TypeVariable> typeParameters() {
        return typeParameters;
    }

    /// {@return a copy of this method type with the given return type}
    ///
    /// @param returnType the new return type (must not be {@code null})
    public JavaMethodType withReturnType(final JavaType returnType) {
        return new JavaMethodType(returnType, parameterTypes, receiverType, thrownTypes, typeParameters);
    }

    /// {@return a copy of this method type with the given parameter types}
    ///
    /// @param parameterTypes the new parameter types (must not be {@code null})
    public JavaMethodType withParameterTypes(final List<JavaType> parameterTypes) {
        return new JavaMethodType(returnType, parameterTypes, receiverType, thrownTypes, typeParameters);
    }

    /// {@return a copy of this method type with the given declared thrown types}
    ///
    /// @param thrownTypes the thrown types (must not be {@code null})
    public JavaMethodType withThrownTypes(final List<JavaType> thrownTypes) {
        return new JavaMethodType(returnType, parameterTypes, receiverType, thrownTypes, typeParameters);
    }

    /// {@return the erased bytecode [MethodTypeDesc] for this method}
    public MethodTypeDesc toMethodTypeDesc() {
        final ClassDesc retDesc = returnType.classDesc();
        final ClassDesc[] paramDescs = parameterTypes.stream().map(JavaType::classDesc).toArray(ClassDesc[]::new);
        return MethodTypeDesc.of(retDesc, paramDescs);
    }

    /// {@return the total number of local variable slots required to store the parameters}
    ///
    /// @param isStatic {@code true} if the method is static, or {@code false} if instance (accounting for {@code this})
    public int parameterSlotCount(final boolean isStatic) {
        int count = isStatic ? 0 : 1;
        for (final JavaType param : parameterTypes) {
            count += param.slotSize();
        }
        return count;
    }

    /// Maps type variables within this method type.
    ///
    /// @param mapper the mapping function (must not be {@code null})
    /// @return the mapped method type
    public JavaMethodType mapTypeVariables(final Function<String, ? extends JavaType.Reference> mapper) {
        final JavaType mappedRet = returnType instanceof JavaType.Reference ref ? ref.mapTypeVariables(mapper) : returnType;
        final List<JavaType> mappedParams = parameterTypes.stream()
                .map(p -> p instanceof JavaType.Reference ref ? ref.mapTypeVariables(mapper) : p)
                .toList();
        final List<JavaType> mappedThrown = thrownTypes.stream()
                .map(t -> t instanceof JavaType.Reference ref ? ref.mapTypeVariables(mapper) : t)
                .toList();
        return new JavaMethodType(mappedRet, mappedParams, receiverType, mappedThrown, typeParameters);
    }

    @Override
    public boolean equals(final Object obj) {
        return obj instanceof JavaMethodType other && equals(other);
    }

    /// Compares this method type to another method type.
    ///
    /// @param other the other method type
    /// @return {@code true} if equal, {@code false} otherwise
    public boolean equals(final JavaMethodType other) {
        return this == other || other != null && returnType.equals(other.returnType)
                && parameterTypes.equals(other.parameterTypes) && Objects.equals(receiverType, other.receiverType)
                && thrownTypes.equals(other.thrownTypes) && typeParameters.equals(other.typeParameters);
    }

    @Override
    public int hashCode() {
        return hash(returnType, parameterTypes, receiverType, thrownTypes, typeParameters);
    }

    @Override
    public String toString() {
        return "(" + String.join(", ", parameterTypes.stream().map(Object::toString).toList()) + ")" + returnType;
    }
}
