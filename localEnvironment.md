### Setup env with semantic search...

- run scripts/download-embedding-model.sh

```
export EMBEDDING_ENABLED=true 
export EMBEDDING_MODEL_DIR="/home/codespace/.cache/jlearning/models/bge-small-en-v1.5"
export VECTOR_SEARCH_MODE="EXACT"
export EMBEDDING_MAX_ITEMS_PER_RUN=5000
export SEMANTIC_SEARCH_ENABLED=true

```