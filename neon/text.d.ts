// The build turns the shared rule and model files into text.
declare module "*.json" { const text: string; export default text; }
declare module "*.txt" { const text: string; export default text; }
