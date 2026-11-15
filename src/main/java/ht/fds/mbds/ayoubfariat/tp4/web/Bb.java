package ht.fds.mbds.ayoubfariat.tp4.web;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.model.SelectItem;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.List;

@Named("bb")
@ViewScoped
public class Bb implements Serializable {
    private static final long serialVersionUID = 1L;
    private String roleSysteme = "Tu es un assistant pédagogique. Réponds en français en t'appuyant sur les documents disponibles.";
    private String question;
    private String reponse;
    private StringBuilder conversation = new StringBuilder();
    private boolean premierEchange = true;
    @Inject private LlmClient llmClient;

    public List<SelectItem> getRolesSysteme() {
        return List.of(new SelectItem("Tu es un assistant pédagogique. Réponds en français en t'appuyant sur les documents disponibles."),
                new SelectItem("Tu es un assistant technique. Explique les notions étape par étape et cite les passages utiles."),
                new SelectItem("Tu es un gestionnaire de projet. Réponds en utilisant le document de gestion de projet."));
    }
    public String getRoleSysteme() { return roleSysteme; }
    public void setRoleSysteme(String roleSysteme) { this.roleSysteme = roleSysteme; }
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getReponse() { return reponse; }
    public void setReponse(String reponse) { this.reponse = reponse; }
    public String getConversation() { return conversation.toString(); }

    public String envoyer() {
        if (question == null || question.isBlank()) {
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "Question vide", "Saisissez une question."));
            return null;
        }
        try {
            if (premierEchange) { llmClient.setSystemRole(roleSysteme); premierEchange = false; }
            reponse = llmClient.chat(question.trim());
            conversation.append("== User :\n").append(question).append("\n== Serveur :\n").append(reponse).append("\n\n");
        } catch (Exception e) {
            reponse = "Erreur : " + e.getMessage();
            FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "Erreur RAG", reponse));
        }
        return null;
    }
    public String nouveauChat() {
        if (llmClient != null) llmClient.clear();
        conversation = new StringBuilder(); question = null; reponse = null; premierEchange = true;
        return null;
    }
}
