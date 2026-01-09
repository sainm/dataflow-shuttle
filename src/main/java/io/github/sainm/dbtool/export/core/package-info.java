/**
 * Core export functionality with Java 21 features and design patterns.
 * 
 * <h2>Key Components</h2>
 * <ul>
 *   <li>{@link io.github.sainm.dbtool.export.core.ExportFacade} - Simplified API facade (Facade Pattern)</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.ExportPipeline} - Export pipeline with transformations (Pipeline Pattern)</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.ExportState} - Sealed interface for export states (State Pattern)</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.StateRepository} - State persistence with serialization strategy (Strategy Pattern)</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.MetadataStore} - Export metadata management</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.ParallelExporter} - Parallel exports with Virtual Threads</li>
 *   <li>{@link io.github.sainm.dbtool.export.core.ExportFunctions} - Functional utilities</li>
 * </ul>
 * 
 * <h2>Java 21 Features Used</h2>
 * <ul>
 *   <li>Sealed interfaces and pattern matching ({@link io.github.sainm.dbtool.export.core.ExportState})</li>
 *   <li>Records for immutable data structures</li>
 *   <li>Virtual Threads for parallel I/O operations</li>
 *   <li>Pattern matching in switch expressions</li>
 *   <li>Functional interfaces and method references</li>
 * </ul>
 * 
 * <h2>Design Patterns</h2>
 * <ul>
 *   <li><b>Facade</b>: {@link io.github.sainm.dbtool.export.core.ExportFacade} provides simplified API</li>
 *   <li><b>Builder</b>: All major classes use builder pattern for construction</li>
 *   <li><b>Strategy</b>: {@link io.github.sainm.dbtool.export.core.StateRepository.StateSerializer} for serialization</li>
 *   <li><b>State</b>: {@link io.github.sainm.dbtool.export.core.ExportState} sealed hierarchy</li>
 *   <li><b>Pipeline</b>: {@link io.github.sainm.dbtool.export.core.ExportPipeline} for data transformation</li>
 *   <li><b>Template Method</b>: Export execution flow in pipeline</li>
 * </ul>
 * 
 * <h2>Usage Example</h2>
 * <pre>{@code
 * // Simple export
 * try (ExportFacade facade = ExportFacade.builder()
 *         .dataSourceManager(dsm)
 *         .stateDir(Path.of("./checkpoints"))
 *         .metadataPath(Path.of("./metadata"))
 *         .useVirtualThreads()
 *         .build()) {
 *     
 *     // Fluent API
 *     ExportResult result = facade.forTable("users")
 *         .toCsv()
 *         .outputPath(Path.of("./output/users.csv"))
 *         .where("status = 'active'")
 *         .mask("email", "phone")
 *         .execute();
 *     
 *     // Incremental export
 *     result = facade.exportIncrementalAuto("orders", "created_at",
 *         ExportOptions.builder()
 *             .outputPath(Path.of("./output/orders.csv"))
 *             .build());
 *     
 *     // Parallel export
 *     List<ExportResult> results = facade.exportParallel(
 *         List.of("users", "orders", "products"),
 *         Path.of("./output"),
 *         ExportFormat.CSV);
 * }
 * }</pre>
 * 
 * @since Java 21
 */
package io.github.sainm.dbtool.export.core;
