# Smart Placement Assistant NLP Service

This is a standalone FastAPI service intended for private calls from the Spring Boot backend. It does not connect to MySQL and is not served by the student frontend.

## Layout

```text
nlp-service/
  app/
    main.py              FastAPI application and endpoints
    schemas.py           Validated request and response models
    nlp/
      analyzer.py        spaCy initialization, normalized skill aliases, section detection
  tests/
    fixtures/
      it_resume.txt      Fictional IT sample
      ece_resume.txt     Fictional ECE/Core sample
      mixed_resume.txt   Fictional mixed-domain sample
      expected_skills.json  Human-labeled expected canonical skills
    test_api.py          API, edge-case, accuracy, and input-sanitization tests
  requirements.txt       Pinned runtime and test dependencies
```

## Run locally

Use Python 3.11–3.13. From this directory, create and activate a virtual environment, install the pinned dependencies, and start Uvicorn bound to loopback:

```powershell
py -3.13 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
python -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```

Health check: `GET http://127.0.0.1:8001/health`

Analysis: `POST http://127.0.0.1:8001/v1/resume/analyze`

```json
{
  "resume_text": "Education\nBSc Computer Science\n\nProjects\nBuilt a Java application."
}
```

The service validates text length (1 to 100,000 characters), rejects extra request fields, and does not log request bodies. Validation responses omit rejected input values. Do not expose this service publicly; production calls should use private networking and service-to-service authentication.

## spaCy model behavior

The pinned `spacy` library is required. The optional statistical model `en_core_web_sm` is loaded when available; otherwise the service uses spaCy's blank English tokenizer so the service and tests can run without downloading a model. Set `SPACY_MODEL` to select an installed compatible model. Statistical pipeline components are not used for extraction in this phase. Skill matching uses the explicit `PhraseMatcher` alias lexicon; section detection uses normalized heading rules. These are lexicon/rule-based NLP steps, not machine learning and not a resume score. The response reports the method used.

The IT, ECE/Core, and mixed samples use fictional identities and human-labeled canonical expected skill sets. The tests compute precision, recall, and F1 for each sample. This tiny fixture set is a regression check for known aliases and false positives, not a claim of general resume-extraction accuracy.

## Tests

```powershell
python -m pytest -q -s
```
