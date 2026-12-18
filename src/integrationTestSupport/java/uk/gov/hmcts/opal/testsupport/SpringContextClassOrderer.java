package uk.gov.hmcts.opal.testsupport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.ClassDescriptor;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.ClassOrdererContext;
import org.junit.jupiter.api.Nested;
import org.junit.platform.commons.support.AnnotationSupport;
import org.junit.platform.commons.support.ReflectionSupport;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.BootstrapUtils;
import org.springframework.test.context.BootstrapWith;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.MergedContextConfiguration;
import org.springframework.test.context.TestContextAnnotationUtils;
import org.springframework.util.ReflectionUtils.MethodFilter;

/** Groups independent top-level tests that can reuse the same Spring context. */
public final class SpringContextClassOrderer implements ClassOrderer {

    @Override
    public void orderClasses(ClassOrdererContext context) {
        List<? extends ClassDescriptor> descriptors = context.getClassDescriptors();
        Map<ClassDescriptor, Set<MergedContextConfiguration>> contexts = new HashMap<>();
        List<Set<MergedContextConfiguration>> groups = new ArrayList<>();
        Map<ClassDescriptor, Integer> positions = new HashMap<>();
        for (ClassDescriptor descriptor : descriptors) {
            Set<MergedContextConfiguration> key = reusableContexts(descriptor.getTestClass());
            int position = positions.size();
            positions.put(descriptor, position);
            if (key == null) {
                continue;
            }
            contexts.put(descriptor, key);
            Set<MergedContextConfiguration> merged = new HashSet<>(key);
            // A class can bridge previously separate groups through its nested tests.
            boolean changed;
            do {
                changed = false;
                for (var iterator = groups.iterator(); iterator.hasNext();) {
                    Set<MergedContextConfiguration> group = iterator.next();
                    if (!Collections.disjoint(merged, group)) {
                        merged.addAll(group);
                        iterator.remove();
                        changed = true;
                    }
                }
            } while (changed);
            groups.add(merged);
        }

        Map<Set<MergedContextConfiguration>, Integer> firstPositions = new HashMap<>();
        for (ClassDescriptor descriptor : descriptors) {
            Set<MergedContextConfiguration> key = contexts.get(descriptor);
            if (key != null) {
                Set<MergedContextConfiguration> group = groups.stream().filter(g -> g.containsAll(key))
                    .findFirst().orElseThrow();
                positions.put(descriptor, firstPositions.computeIfAbsent(group, unused -> positions.get(descriptor)));
            }
        }

        // Stable sort keeps discovery order among classes with the same position.
        descriptors.sort(Comparator.comparingInt(positions::get));
    }

    private static Set<MergedContextConfiguration> reusableContexts(Class<?> testClass) {
        if (testClass.getEnclosingClass() != null || dirtiesContext(testClass)) {
            return null;
        }
        if (!TestContextAnnotationUtils.hasAnnotation(testClass, BootstrapWith.class)
            && !TestContextAnnotationUtils.hasAnnotation(testClass, ContextConfiguration.class)) {
            return null;
        }

        Set<MergedContextConfiguration> configurations = new HashSet<>();
        return collectContexts(testClass, configurations) ? Set.copyOf(configurations) : null;
    }

    private static boolean collectContexts(Class<?> testClass, Set<MergedContextConfiguration> configurations) {
        if (dirtiesContext(testClass)) {
            return false;
        }
        MergedContextConfiguration configuration = BootstrapUtils.resolveTestContextBootstrapper(testClass)
            .buildMergedContextConfiguration();
        if (configuration.getParent() != null) {
            return false;
        }
        configurations.add(configuration);
        for (Class<?> nested : ReflectionSupport.findNestedClasses(
            testClass, candidate -> AnnotationSupport.isAnnotated(candidate, Nested.class))) {
            if (!collectContexts(nested, configurations)) {
                return false;
            }
        }
        return true;
    }

    private static boolean dirtiesContext(Class<?> testClass) {
        return TestContextAnnotationUtils.hasAnnotation(testClass, DirtiesContext.class)
            || !MethodIntrospector.selectMethods(testClass,
                (MethodFilter) method -> AnnotatedElementUtils.hasAnnotation(method, DirtiesContext.class)).isEmpty();
    }
}
