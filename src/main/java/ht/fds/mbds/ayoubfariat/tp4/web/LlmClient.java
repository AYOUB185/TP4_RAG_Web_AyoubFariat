package ht.fds.mbds.ayoubfariat.tp4.web;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.ClassPathDocumentLoader;
import dev.langchain4j.data.document.parser.apache.tika.ApacheTikaDocumentParser;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.chat.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.google.genai.GoogleGenAiChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.bgesmallenv15.BgeSmallEnV15EmbeddingModel;
import dev.langchain4j.rag.DefaultRetrievalAugmentor;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.rag.content.retriever.WebSearchContentRetriever;
import dev.langchain4j.rag.query.Query;
import dev.langchain4j.rag.query.router.LanguageModelQueryRouter;
import dev.langchain4j.rag.query.router.QueryRouter;
import dev.langchain4j.rag.query.transformer.CompressingQueryTransformer;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import dev.langchain4j.web.search.tavily.TavilyWebSearchEngine;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.Dependent;
import java.io.Serializable;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Application Web TP4 : 2 PDF, transformation de question, routage multi-sources
 * et recherche Tavily optionnelle. Les composants métier restent séparés du backing bean JSF.
 */
@Dependent
public class LlmClient implements Serializable {
    private static final long serialVersionUID = 1L;
    private transient ChatMemory chatMemory;
    private transient Assistant assistant;

    @PostConstruct
    public void init() {
        String key = System.getenv("GEMINI_API_KEY");
        if (key == null || key.isBlank()) key = System.getenv("GOOGLE_AI_GEMINI_API_KEY");
        if (key == null || key.isBlank()) throw new IllegalStateException("Variable GEMINI_API_KEY absente.");
        ChatModel model = GoogleGenAiChatModel.builder()
                .apiKey(key).modelName(System.getenv().getOrDefault("GEMINI_MODEL", "gemini-3.8-flash"))
                .temperature(0.4).logRequestsAndResponses(true).build();

        EmbeddingModel embeddingModel = new BgeSmallEnV15EmbeddingModel();
        ContentRetriever ragRetriever = createPdfRetriever("support-rag.pdf", embeddingModel);
        ContentRetriever gestionRetriever = createPdfRetriever("guide-gestion-projet.pdf", embeddingModel);

        Map<ContentRetriever, String> sourceDescriptions = new LinkedHashMap<>();
        sourceDescriptions.put(ragRetriever, "Support PDF sur l'intelligence artificielle, le RAG, les embeddings et LangChain4j.");
        sourceDescriptions.put(gestionRetriever, "Guide PDF de gestion de projet : périmètre, planning, risques, communication et suivi.");

        String tavilyKey = System.getenv("TAVILY_API_KEY");
        if (tavilyKey != null && !tavilyKey.isBlank()) {
            var engine = TavilyWebSearchEngine.builder().apiKey(tavilyKey).build();
            ContentRetriever webRetriever = WebSearchContentRetriever.builder().webSearchEngine(engine).maxResults(3).build();
            sourceDescriptions.put(webRetriever, "Recherche Web pour les actualités, événements récents et informations externes aux PDF.");
        }

        var router = new LanguageModelQueryRouter(model, sourceDescriptions);
        var augmentor = DefaultRetrievalAugmentor.builder()
                // Fonctionnalité du test 2 : reformule les questions de suivi à l'aide de la mémoire.
                .queryTransformer(new CompressingQueryTransformer(model))
                // Fonctionnalité du test 3 : choisit la ou les sources documentaires pertinentes.
                .queryRouter(router)
                .build();
        chatMemory = MessageWindowChatMemory.withMaxMessages(20);
        assistant = AiServices.builder(Assistant.class)
                .chatModel(model).chatMemory(chatMemory).retrievalAugmentor(augmentor).build();
    }

    private static ContentRetriever createPdfRetriever(String file, EmbeddingModel embeddingModel) {
        Document document = ClassPathDocumentLoader.loadDocument(file, new ApacheTikaDocumentParser());
        var chunks = DocumentSplitters.recursive(300, 30).split(document);
        List<Embedding> embeddings = embeddingModel.embedAll(chunks).content();
        EmbeddingStore<TextSegment> store = new InMemoryEmbeddingStore<>();
        store.addAll(embeddings, chunks);
        return EmbeddingStoreContentRetriever.builder().embeddingStore(store).embeddingModel(embeddingModel)
                .maxResults(2).minScore(0.5).build();
    }

    public void setSystemRole(String role) {
        ensureInitialized();
        chatMemory.clear();
        if (role != null && !role.isBlank()) chatMemory.add(SystemMessage.from(role));
    }
    public String chat(String prompt) { ensureInitialized(); return assistant.chat(prompt); }
    public void clear() { ensureInitialized(); chatMemory.clear(); }
    private void ensureInitialized() { if (assistant == null || chatMemory == null) init(); }
}
