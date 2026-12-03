package dev.jeka.ide.intellij.extension.depcheck;

import com.intellij.lang.annotation.AnnotationBuilder;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.ExternalAnnotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.psi.PsiAnnotation;
import com.intellij.psi.PsiAnnotationMemberValue;
import com.intellij.psi.PsiAssignmentExpression;
import com.intellij.psi.PsiCall;
import com.intellij.psi.PsiComment;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiExpressionList;
import com.intellij.psi.PsiField;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiLiteralExpression;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifierListOwner;
import com.intellij.psi.PsiParameter;
import com.intellij.psi.PsiReferenceExpression;
import com.intellij.psi.util.PsiTreeUtil;
import dev.jeka.core.api.depmanagement.JkDepSuggest;
import dev.jeka.core.api.depmanagement.JkRepo;
import dev.jeka.core.api.depmanagement.JkRepoSet;
import dev.jeka.core.tool.JkDep;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.kotlin.psi.KtAnnotationEntry;
import org.jetbrains.kotlin.psi.KtFile;
import org.jetbrains.kotlin.psi.KtStringTemplateExpression;
import org.jetbrains.kotlin.psi.KtTypeReference;
import org.jetbrains.kotlin.psi.ValueArgument;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Underlines the dependency coordinates of {@code jeka.project.deps} files, {@code @JkDep} annotations and
 * {@code //DEPS} comments (in Java and Kotlin) and Java {@code @JkDepSuggest} strings whose module or version can't be found in the download repositories.
 * The repositories are queried in the background, after the editor settles.
 */
public class DependencyCoordinateAnnotator
        extends ExternalAnnotator<DependencyCoordinateAnnotator.Info, List<DependencyCoordinateAnnotator.Problem>> {

    private static final String DEPS_FILE = "jeka.project.deps";

    /**
     * @param versionOnly      true when the text is only a version, whose module comes from elsewhere
     *                         (a {@code @JkDepSuggest} hint): only the version is then reported
     * @param inVersionSection true for a coordinate of the [version] section of a jeka.project.deps file,
     *                         where a BOM must be declared with {@code @pom} to be imported
     * @param versionless      true for a dependency of a jeka.project.deps file declared without version,
     *                         which the [version] section must then provide
     */
    record Candidate(TextRange range, CheckedCoordinate coordinate, boolean versionOnly, boolean inVersionSection,
                     boolean versionless) {

        Candidate(TextRange range, CheckedCoordinate coordinate) {
            this(range, coordinate, false, false, false);
        }
    }

    /**
     * @param declaredVersions the versions declared in the [version] section, for a jeka.project.deps file,
     *                         without those of the parent files; null for other files
     */
    record Info(Path baseDir, List<Candidate> candidates, DeclaredVersions declaredVersions) {
    }

    /**
     * @param appendAtPom true when '@pom' can be appended at the end of the range to fix the problem
     * @param replacement a text to replace the range with to fix the problem, or null
     */
    record Problem(TextRange range, String message, HighlightSeverity severity, boolean appendAtPom,
                   String replacement) {

        Problem(TextRange range, String message) {
            this(range, message, HighlightSeverity.ERROR, false, null);
        }
    }

    @Override
    public @Nullable Info collectInformation(@NotNull PsiFile file) {
        final List<Candidate> candidates;
        DeclaredVersions declaredVersions = null;
        if (DEPS_FILE.equals(file.getName())) {
            candidates = inDepsFile(file.getText());
            declaredVersions = DeclaredVersions.parse(file.getText());
        } else if (file instanceof PsiJavaFile) {
            candidates = inJavaFile(file);
        } else if (file instanceof KtFile) {
            candidates = inKotlinFile(file);
        } else {
            return null;
        }
        if (candidates.isEmpty()) {
            return null;
        }
        Path baseDir = baseDir(file);
        return baseDir == null ? null : new Info(baseDir, candidates, declaredVersions);
    }

    @Override
    public @Nullable List<Problem> doAnnotate(Info info) {
        JkRepoSet repos;
        try {
            repos = JkExternalToolApi.getDownloadRepos(info.baseDir());
        } catch (RuntimeException e) {
            return List.of();
        }
        String repoUrls = repos.getRepos().stream()
                .map(JkRepo::getUrl)
                .map(String::valueOf)
                .collect(Collectors.joining(", "));
        Map<String, RepoModuleLookup.Result> results = new HashMap<>();
        DeclaredVersions declaredVersions = info.declaredVersions() == null ? null
                : withParentFiles(info.declaredVersions(), info.baseDir());
        List<Problem> problems = new ArrayList<>();
        for (Candidate candidate : info.candidates()) {
            ProgressManager.checkCanceled();
            CheckedCoordinate coordinate = candidate.coordinate();
            RepoModuleLookup.Result result = results.computeIfAbsent(coordinate.moduleId(),
                    moduleId -> RepoModuleLookup.lookup(repos, moduleId));
            if (result.moduleMissing() && !candidate.versionOnly()) {
                problems.add(new Problem(candidate.range(), "Module '" + coordinate.moduleId()
                        + "' not found in the download repositories (" + repoUrls + ")"));
            } else if (coordinate.version() != null && result.versionMissing(coordinate.version())) {
                TextRange versionRange = TextRange.from(
                        candidate.range().getStartOffset() + coordinate.versionStart(),
                        coordinate.version().length());
                problems.add(new Problem(versionRange, "Version '" + coordinate.version() + "' of '"
                        + coordinate.moduleId() + "' not found in the download repositories (" + repoUrls + ")"));
            } else if (candidate.versionless() && declaredVersions != null
                    && !versionMaybeProvided(declaredVersions, coordinate.moduleId(), repos)) {
                problems.add(new Problem(candidate.range(), "No version for '" + coordinate.moduleId()
                        + "': it is neither set in the [version] section nor managed by a BOM imported there "
                        + "with @pom"));
            } else if (candidate.inVersionSection() && !coordinate.pom() && coordinate.version() != null
                    && isBom(repos, coordinate)) {
                // Legal, but suspicious: the BOM's managed versions are not imported.
                problems.add(new Problem(candidate.range(), "This only sets the version of '"
                        + coordinate.moduleId() + "' itself. As it is a BOM, add @pom to import the versions "
                        + "it manages.", HighlightSeverity.WEAK_WARNING, true, null));
            } else if (coordinate.plain() && !candidate.inVersionSection() && !candidate.versionOnly()) {
                Problem problem = pomOnlyProblem(candidate, repos);
                if (problem != null) {
                    problems.add(problem);
                }
            }
        }
        return problems;
    }

    @Override
    public void apply(@NotNull PsiFile file, List<Problem> problems, @NotNull AnnotationHolder holder) {
        if (problems == null) {
            return;
        }
        int length = file.getTextLength();
        for (Problem problem : problems) {
            if (problem.range().getEndOffset() > length) {
                continue;
            }
            AnnotationBuilder builder = holder.newAnnotation(problem.severity(), problem.message())
                    .range(problem.range());
            if (problem.appendAtPom()) {
                builder = builder.withFix(new AppendAtPomFix(problem.range().getEndOffset()));
            }
            if (problem.replacement() != null) {
                builder = builder.withFix(new ReplaceCoordinateFix(problem.range(), problem.replacement()));
            }
            builder.create();
        }
    }

    /**
     * Finds the coordinates declared in a jeka.project.deps file, following the rules of JeKa's
     * {@code JkDependenciesTxt}: '#' starts a comment, '[...]' is a section header, and lines starting
     * with '!' are exclusions, which are not checked.
     */
    static List<Candidate> inDepsFile(String text) {
        List<Candidate> result = new ArrayList<>();
        for (DepsFileEntries.Entry entry : DepsFileEntries.of(text)) {
            String entryText = entry.text();
            if (entryText.startsWith("!") || entryText.startsWith("-")) {
                continue;
            }
            CheckedCoordinate coordinate = CheckedCoordinate.parse(entryText);
            if (coordinate != null) {
                boolean versionless = !entry.inVersionSection() && CheckedCoordinate.hasNoVersion(entryText);
                result.add(new Candidate(TextRange.from(entry.start(), entryText.length()), coordinate,
                        false, entry.inVersionSection(), versionless));
            }
        }
        return result;
    }

    /**
     * Adds the [version] sections of the jeka.project.deps files of the parent dirs, which JeKa reads too.
     */
    private static DeclaredVersions withParentFiles(DeclaredVersions declaredVersions, Path baseDir) {
        DeclaredVersions result = declaredVersions;
        Path dir = baseDir.getParent();
        for (int i = 0; dir != null && i < 10; i++, dir = dir.getParent()) {
            Path parentFile = dir.resolve(DEPS_FILE);
            if (!Files.isRegularFile(parentFile)) {
                break;
            }
            try {
                result = result.and(DeclaredVersions.parse(Files.readString(parentFile)));
            } catch (IOException | RuntimeException e) {
                return result.and(new DeclaredVersions(Set.of(), List.of(), List.of(), true));
            }
        }
        return result;
    }

    private static boolean isBom(JkRepoSet repos, CheckedCoordinate coordinate) {
        PomReader.Facts facts = RepoModuleLookup.pomFacts(repos, coordinate.moduleId(), coordinate.version());
        return facts != null && facts.bom();
    }

    // A plain coordinate designates the main artifact, which a pom-packaged module (relocated module, BOM...)
    // doesn't have, so that its resolution fails.
    private static Problem pomOnlyProblem(Candidate candidate, JkRepoSet repos) {
        CheckedCoordinate coordinate = candidate.coordinate();
        PomReader.Facts facts = RepoModuleLookup.pomFacts(repos, coordinate.moduleId(), coordinate.version());
        if (facts == null || !facts.pomOnly()) {
            return null;
        }
        String declared = coordinate.moduleId() + ":" + coordinate.version();
        if (facts.relocation() != null) {
            return new Problem(candidate.range(), "'" + declared + "' has been relocated to '" + facts.relocation()
                    + "': it has no jar, only a POM", HighlightSeverity.ERROR, false, facts.relocation());
        }
        String hint = facts.bom() ? " It is a BOM: add @pom to import the versions it manages." : "";
        return new Problem(candidate.range(), "'" + declared + "' has no jar, only a POM." + hint,
                HighlightSeverity.ERROR, facts.bom(), null);
    }

    // Returns false only when it is sure that no version is provided.
    private static boolean versionMaybeProvided(DeclaredVersions declaredVersions, String moduleId, JkRepoSet repos) {
        if (declaredVersions.uncertain() || declaredVersions.sets(moduleId)) {
            return true;
        }
        boolean unknown = false;
        for (DeclaredVersions.Bom bom : declaredVersions.boms()) {
            ProgressManager.checkCanceled();
            Set<String> managed = RepoModuleLookup.managedModules(repos, bom.moduleId(), bom.version());
            if (managed == null) {
                unknown = true;
            } else if (managed.contains(moduleId)) {
                return true;
            }
        }
        return unknown;
    }

    private static List<Candidate> inJavaFile(PsiFile file) {
        List<Candidate> result = new ArrayList<>();
        addDepsComments(file, result);
        for (PsiAnnotation annotation : PsiTreeUtil.findChildrenOfType(file, PsiAnnotation.class)) {
            if (!JkDep.class.getName().equals(annotation.getQualifiedName())) {
                continue;
            }
            PsiAnnotationMemberValue value = annotation.findDeclaredAttributeValue("value");
            if (!(value instanceof PsiLiteralExpression literal) || !(literal.getValue() instanceof String text)) {
                continue;
            }
            // Skip literals with escapes, whose text offsets don't match their value.
            if (!literal.getText().equals("\"" + text + "\"")) {
                continue;
            }
            CheckedCoordinate coordinate = CheckedCoordinate.parse(text);
            if (coordinate != null) {
                int start = literal.getTextRange().getStartOffset() + 1;
                result.add(new Candidate(TextRange.from(start, text.length()), coordinate));
            }
        }
        addJkDepSuggestStrings(file, result);
        return result;
    }

    private static List<Candidate> inKotlinFile(PsiFile file) {
        List<Candidate> result = new ArrayList<>();
        addDepsComments(file, result);
        for (KtAnnotationEntry annotation : PsiTreeUtil.findChildrenOfType(file, KtAnnotationEntry.class)) {
            // Matched by name, as JeKa's SourceParser reads @JkDep textually.
            KtTypeReference type = annotation.getTypeReference();
            String typeName = type == null ? "" : type.getText();
            if (!typeName.equals(JkDep.class.getSimpleName()) && !typeName.equals(JkDep.class.getName())) {
                continue;
            }
            List<? extends ValueArgument> arguments = annotation.getValueArguments();
            if (arguments.size() != 1
                    || !(arguments.get(0).getArgumentExpression() instanceof KtStringTemplateExpression template)) {
                continue;
            }
            String literal = template.getText();
            // Skip raw strings, templates and escapes, whose text offsets don't match their value.
            if (literal.length() < 2 || literal.startsWith("\"\"\"") || !literal.startsWith("\"")
                    || !literal.endsWith("\"") || literal.contains("$") || literal.contains("\\")) {
                continue;
            }
            String text = literal.substring(1, literal.length() - 1);
            CheckedCoordinate coordinate = CheckedCoordinate.parse(text);
            if (coordinate != null) {
                int start = template.getTextRange().getStartOffset() + 1;
                result.add(new Candidate(TextRange.from(start, text.length()), coordinate));
            }
        }
        return result;
    }

    private static void addDepsComments(PsiFile file, List<Candidate> result) {
        CharSequence fileText = file.getViewProvider().getContents();
        for (PsiComment comment : PsiTreeUtil.findChildrenOfType(file, PsiComment.class)) {
            int start = comment.getTextRange().getStartOffset();
            // JeKa only reads //DEPS comments starting a line.
            if (start > 0 && fileText.charAt(start - 1) != '\n') {
                continue;
            }
            Candidate candidate = inDepsComment(comment.getText(), start);
            if (candidate != null) {
                result.add(candidate);
            }
        }
    }

    /**
     * Adds the string literals passed to a {@code @JkDepSuggest} parameter, or assigned to a
     * {@code @JkDepSuggest} field, as the completion contributor proposes coordinates for them.
     */
    private static void addJkDepSuggestStrings(PsiFile file, List<Candidate> result) {
        // Cheap filter, to avoid resolving the string literals of files not using JeKa
        if (!StringUtil.contains(file.getViewProvider().getContents(), "dev.jeka")) {
            return;
        }
        for (PsiLiteralExpression literal : PsiTreeUtil.findChildrenOfType(file, PsiLiteralExpression.class)) {
            if (!(literal.getValue() instanceof String text) || text.isBlank()
                    || !literal.getText().equals("\"" + text + "\"")) {
                continue;
            }
            PsiModifierListOwner owner = depSuggestOwner(literal);
            PsiAnnotation annotation = owner == null ? null : owner.getAnnotation(JkDepSuggest.class.getName());
            if (annotation == null) {
                continue;
            }
            PsiHelper.DependencySuggest suggest = PsiHelper.toDepSuggest(annotation);
            if (suggest.isEnumerated()) {
                continue;
            }
            TextRange range = TextRange.from(literal.getTextRange().getStartOffset() + 1, text.length());
            if (suggest.versionOnly()) {
                CheckedCoordinate coordinate = CheckedCoordinate.parse(suggest.hint() + text);
                if (coordinate != null && coordinate.version() != null
                        && coordinate.versionStart() == suggest.hint().length()) {
                    result.add(new Candidate(range,
                            new CheckedCoordinate(coordinate.moduleId(), coordinate.version(), 0), true, false, false));
                }
            } else {
                CheckedCoordinate coordinate = CheckedCoordinate.parse(text);
                if (coordinate != null) {
                    result.add(new Candidate(range, coordinate));
                }
            }
        }
    }

    private static PsiModifierListOwner depSuggestOwner(PsiLiteralExpression literal) {
        PsiElement parent = literal.getParent();
        if (parent instanceof PsiExpressionList arguments && arguments.getParent() instanceof PsiCall call) {
            PsiMethod method = call.resolveMethod();
            if (method == null) {
                return null;
            }
            PsiParameter[] parameters = method.getParameterList().getParameters();
            int index = Arrays.asList(arguments.getExpressions()).indexOf(literal);
            if (parameters.length == 0 || index < 0) {
                return null;
            }
            // Arguments beyond the parameters are varargs.
            return parameters[Math.min(index, parameters.length - 1)];
        }
        if (parent instanceof PsiAssignmentExpression assignment && assignment.getRExpression() == literal
                && assignment.getLExpression() instanceof PsiReferenceExpression reference
                && reference.resolve() instanceof PsiField field) {
            return field;
        }
        if (parent instanceof PsiField field) {  // field initializer
            return field;
        }
        return null;
    }

    /**
     * Finds the coordinate of a {@code //DEPS} comment starting at {@code commentStart}, as JeKa's
     * {@code SourceParser} reads it: the rest of the line after {@code //DEPS}.
     */
    static Candidate inDepsComment(String commentText, int commentStart) {
        String marker = "//DEPS ";
        if (!commentText.startsWith(marker)) {
            return null;
        }
        String value = commentText.substring(marker.length());
        String trimmed = value.trim();
        CheckedCoordinate coordinate = CheckedCoordinate.parse(trimmed);
        if (coordinate == null) {
            return null;
        }
        int start = commentStart + marker.length() + value.indexOf(trimmed);
        return new Candidate(TextRange.from(start, trimmed.length()), coordinate);
    }

    // The repositories are configured in the jeka.properties of the base dir.
    private static Path baseDir(PsiFile file) {
        VirtualFile virtualFile = file.getOriginalFile().getVirtualFile();
        if (virtualFile == null) {
            return null;
        }
        if (DEPS_FILE.equals(file.getName())) {
            VirtualFile parent = virtualFile.getParent();
            return parent == null ? null : parent.toNioPath();
        }
        Module module = ModuleUtil.findModuleForFile(virtualFile, file.getProject());
        return module == null ? null : ModuleHelper.getModuleDirPath(module);
    }
}
