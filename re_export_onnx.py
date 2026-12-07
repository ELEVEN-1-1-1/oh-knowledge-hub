import os
os.environ["KMP_DUPLICATE_LIB_OK"] = "TRUE"

from transformers import AutoTokenizer, AutoModel
import torch

model_dir = os.path.abspath('models/bge-small-zh-v1.5')
print(f'Loading from {model_dir}...')

# 删掉旧 ONNX
for f in os.listdir(model_dir):
    if f.startswith('model.onnx'):
        os.remove(os.path.join(model_dir, f))
        print(f'  Removed {f}')

tok = AutoTokenizer.from_pretrained(model_dir, local_files_only=True)
model = AutoModel.from_pretrained(model_dir, local_files_only=True)
model.eval()

# 用 512 长度的 dummy 输入导出（固定维度，避免动态轴问题）
dummy = tok('这是一个测试句子' + '。' * 250, return_tensors='pt', padding='max_length', truncation=True, max_length=512)
print(f'  Input shape: {dummy["input_ids"].shape}')  # [1, 512]

out = model_dir + '/model.onnx'
torch.onnx.export(
    model,
    (dummy['input_ids'], dummy['attention_mask']),
    out,
    input_names=['input_ids', 'attention_mask'],
    output_names=['last_hidden_state'],
    opset_version=18,
    do_constant_folding=True,
)

size = os.path.getsize(out) / 1024 / 1024
print(f'Done! model.onnx: {size:.1f} MB')
