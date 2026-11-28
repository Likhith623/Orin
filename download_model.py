import urllib.request
import os
url = "https://storage.googleapis.com/mediapipe-models/text_embedder/universal_sentence_encoder/float32/1/universal_sentence_encoder.tflite"
print(f"Downloading {url}...")
urllib.request.urlretrieve(url, "app/src/main/ml/universal_sentence_encoder.tflite")
print("Done!")
