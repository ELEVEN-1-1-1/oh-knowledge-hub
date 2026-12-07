import os
os.environ["KMP_DUPLICATE_LIB_OK"] = "TRUE"
os.environ["HF_ENDPOINT"] = "https://hf-mirror.com"

from optimum.onnxruntime import ORTModelForFeatureExtraction
from transformers import AutoTokenizer

model_id = "BAAI/bge-small-zh-v1.5"
save_dir = "models/bge-small-zh-v1.5"

print("Step 1: Downloading and converting to ONNX...")
model = ORTModelForFeatureExtraction.from_pretrained(model_id, export=True)
tokenizer = AutoTokenizer.from_pretrained(model_id)

print("Step 2: Saving files...")
model.save_pretrained(save_dir)
tokenizer.save_pretrained(save_dir)

size = os.path.getsize(os.path.join(save_dir, "model.onnx")) / 1024 / 1024
print(f"Done! model.onnx: {size:.1f} MB")

# List all files
for f in os.listdir(save_dir):
    sz = os.path.getsize(os.path.join(save_dir, f))
    print(f"  {f}: {sz/1024/1024:.1f} MB")
